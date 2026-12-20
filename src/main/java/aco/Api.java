package aco;

import java.nio.file.Path;
import java.util.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api")
class Api implements ApplicationRunner {
    private static final Logger LOG=LoggerFactory.getLogger(Api.class);
    private final Store store;
    private final String key,other;

    Api(Store store,@Value("${API_KEY}") String key,@Value("${SECOND_KEY:}") String other){
        this.store=store;
        this.key=key;
        this.other=other;
        if(key.isBlank()||key.equals(other))throw new IllegalStateException("Configure distinct credentials");
    }

    @ModelAttribute("tenant")
    String authenticate(@RequestHeader(value="Authorization",defaultValue="") String header,HttpServletResponse response){
        response.setHeader("Cache-Control","no-store");
        if(header.equals("Bearer "+key))return "copper";
        if(!other.isBlank() && header.equals("Bearer "+other))return "secondary";
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    public void run(ApplicationArguments args){
        if(store.status("copper").containsKey("state"))refresh("copper");
    }

    @PostMapping("/ingest")
    synchronized Map<String,Object> refresh(@ModelAttribute("tenant") String tenant){
        if(!tenant.equals("copper"))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        try {
            var result=Merge.read(Path.of("fixtures"));
            store.publish(tenant,result);
            LOG.info("Published {} golden records from {} rows",result.people().size(),result.raw());
        } catch(Exception e){
            store.db.update("update runs set failed=true where tenant=?",tenant);
            LOG.error("Ingestion failed: {}",e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        return store.status(tenant);
    }

    @GetMapping("/status")
    Map<String,Object> status(@ModelAttribute("tenant") String tenant){return store.status(tenant);}

    record Query(String id,String name,String manager,int offset){}
    @PostMapping("/lookup")
    JsonNode lookup(@ModelAttribute("tenant") String tenant,@RequestBody Query q){
        return store.find(tenant,"and id=?",q.id()).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/search")
    List<JsonNode> search(@ModelAttribute("tenant") String tenant,@RequestBody Query q){
        String name=Objects.toString(q.name(),"").strip().toLowerCase(Locale.ROOT);
        return store.find(tenant,"order by id").stream()
            .filter(n->(n.path("first_name").asText()+" "+n.path("last_name").asText()).toLowerCase(Locale.ROOT).contains(name))
            .skip(Math.max(q.offset(),0)).limit(50).toList();
    }

    @PostMapping("/priority")
    Map<String,Object> priority(@ModelAttribute("tenant") String tenant,@RequestBody Query q){
        if(q.manager()==null||q.manager().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var info=store.status(tenant);
        boolean stale=Boolean.TRUE.equals(info.get("stale"));
        var sorted=store.find(tenant,"and manager=? and eligible=true",q.manager()).stream()
            .sorted(Merge.PRIORITY).skip(Math.max(q.offset(),0)).limit(50).map(n->n.get("id").asText()).toList();
        return Map.of("status",info,"outreachAllowed",!stale,"worklist",stale?List.of():sorted,
            "readOnlyPreview",stale?sorted:List.of());
    }
}
