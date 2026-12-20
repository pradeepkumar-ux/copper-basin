package aco;

import java.time.*;
import java.util.*;
import java.nio.file.*;
import java.security.MessageDigest;
import static java.util.stream.Collectors.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;

final class Merge {
    record Result(LocalDate snapshot, int raw, int claims, int closed, List<ObjectNode> people) {}
    static final ObjectMapper json = new ObjectMapper();
    static final Map<String,String> aliases = Map.of("pat","patricia","paco","francisco","bob","robert");

    static String digest(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch(Exception ex){throw new IllegalStateException(ex);}
    }

    static String identity(JsonNode n) {
        String first=n.required("first_name").asText().strip().toLowerCase(Locale.ROOT);
        String last=n.required("last_name").asText().strip().toLowerCase(Locale.ROOT);
        String phone=n.path("phone").asText("").replaceAll("[^0-9]","").replaceFirst("^1([0-9]{10})$","$1");
        if(phone.length()!=10 || last.isBlank() || first.isBlank() || !n.path("birth_year").isInt())
            return "review:"+n.required("member_key").asText();
        return String.join("|",last,n.get("birth_year").asText(),phone,aliases.getOrDefault(first,first));
    }

    static Instant time(JsonNode row) {
        String value=row.path("last_contact_at").asText(null);
        if(value==null)value=row.path("updated_at").asText(null);
        return value==null?Instant.MIN:Instant.parse(value);
    }

    static Result read(Path dir) throws Exception {
        List<JsonNode> files=new ArrayList<>();
        for(String name:List.of("members_page_1","members_page_2","members_page_3","recent_claims"))
            files.add(json.readTree(dir.resolve(name+".json").toFile()));
        return build(files);
    }

    static Result build(List<JsonNode> files) {
        Map<Integer,JsonNode> pages=new TreeMap<>();
        Set<JsonNode> claims=new HashSet<>();
        Set<JsonNode> rows=new HashSet<>();
        boolean received=false;
        for(JsonNode file:files){
            if(!file.path("data").isArray())throw new IllegalArgumentException();
            if(!file.has("page")){
                file.get("data").forEach(claims::add);
                received=true;
            } else {
                JsonNode old=pages.put(file.get("page").asInt(),file);
                if(old!=null&&!old.equals(file))throw new IllegalArgumentException();
            }
        }
        if(!received||!pages.containsKey(1))throw new IllegalArgumentException();
        LocalDate date=LocalDate.parse(pages.get(1).required("snapshot_date").asText());
        for(int i=1;i<=pages.size();i++){
            JsonNode p=pages.get(i);
            if(p==null||p.path("total_pages").asInt()!=pages.size()||
                !date.toString().equals(p.path("snapshot_date").asText())||
                (i<pages.size() && p.get("data").size()!=p.path("page_size").asInt())||
                (i==pages.size())!=p.required("next_page").isNull())throw new IllegalArgumentException();
            p.get("data").forEach(rows::add);
        }
        Map<String,Set<String>> closures=new HashMap<>();
        for(JsonNode c:claims){
            if("closes_gap".equals(c.path("note").asText()) &&
                LocalDate.parse(c.required("service_date").asText()).isAfter(date))
                closures.computeIfAbsent(c.required("member_key").asText(),k->new HashSet<>()).add(c.required("code").asText());
        }
        var groups=rows.stream().collect(groupingBy(Merge::identity,TreeMap::new,toList()));
        List<ObjectNode> people=new ArrayList<>();
        int closed=0;
        for(var entry:groups.entrySet()){
            var group=entry.getValue();
            JsonNode winner=Collections.max(group,Comparator.comparing(Merge::time)
                .thenComparing(n->digest(n.toString())));
            ObjectNode person=winner.deepCopy();
            var keys=new TreeSet<String>();
            var gaps=new TreeSet<String>();
            boolean blocked=false,dead=false,phone=true,sms=true;
            for(JsonNode n:group){
                keys.add(n.required("member_key").asText());
                var prefs=n.path("contact_prefs");
                blocked |= !Boolean.FALSE.equals(prefs.path("do_not_contact").booleanValue()) || !prefs.path("do_not_contact").isBoolean();
                dead |= "deceased".equals(n.path("enrollment_status").asText());
                phone &= prefs.path("phone").asBoolean(false);
                sms &= prefs.path("sms").asBoolean(false);
                if(time(n).equals(time(winner)))n.required("open_gaps").forEach(g->gaps.add(g.asText()));
            }
            int before=gaps.size();
            keys.forEach(k->gaps.removeAll(closures.getOrDefault(k,Set.of())));
            closed+=before-gaps.size();
            person.put("id",digest(entry.getKey()));
            person.set("source_keys",json.valueToTree(keys));
            person.set("open_gaps",json.valueToTree(gaps));
            person.putObject("contact_prefs").put("do_not_contact",blocked).put("phone",phone).put("sms",sms);
            if(dead)person.put("enrollment_status","deceased");
            person.put("eligible", !blocked && phone && !gaps.isEmpty() && !entry.getKey().startsWith("review:")
                && "active".equals(person.path("enrollment_status").asText())
                && !"wrong_number".equals(person.path("last_contact_outcome").asText()));
            people.add(person);
        }
        return new Result(date,rows.size(),claims.size(),closed,people);
    }

    static final Comparator<JsonNode> PRIORITY=Comparator
        .comparingDouble((JsonNode n)->-n.path("risk_score").asDouble())
        .thenComparingInt(n->-n.get("open_gaps").size())
        .thenComparing(Merge::time).thenComparing(n->n.get("id").asText());
}
