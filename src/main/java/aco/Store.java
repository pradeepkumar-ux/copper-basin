package aco;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

@Service
class Store {
    final JdbcTemplate db;
    Store(JdbcTemplate db){this.db=db;}

    // Publish only after every page and the claims file have been validated.
    @Transactional
    public void publish(String tenant, Merge.Result result){
        db.update("delete from golden where tenant=?",tenant);
        db.batchUpdate("insert into golden(tenant,id,manager,eligible,payload) values(?,?,?,?,?)",
            result.people(),200,(s,n)->{
                s.setString(1,tenant);
                s.setString(2,n.get("id").asText());
                s.setString(3,n.required("care_manager").asText());
                s.setBoolean(4,n.get("eligible").asBoolean());
                s.setString(5,n.toString());
            });
        long count=result.people().stream().filter(p->p.get("eligible").asBoolean()).count();
        db.update("delete from runs where tenant=?",tenant);
        db.update("insert into runs values(?,?,current_timestamp,?,?,?,?,?,false)",tenant,result.snapshot(),
            result.raw(),result.people().size(),result.claims(),result.closed(),count);
    }

    Map<String,Object> status(String tenant){
        var rows=db.queryForList("select * from runs where tenant=?",tenant);
        if(rows.isEmpty())return Map.of("stale",true,"state","empty");
        var info=rows.get(0);
        var source=LocalDate.parse(info.get("snapshot").toString());
        var now=ZonedDateTime.now(ZoneId.of("America/New_York"));
        var due=now.toLocalTime().isBefore(LocalTime.of(8,30))?now.toLocalDate().minusDays(1):now.toLocalDate();
        info.put("stale",Boolean.TRUE.equals(info.get("failed"))||source.isBefore(due));
        info.put("age_days",java.time.temporal.ChronoUnit.DAYS.between(source,now.toLocalDate()));
        return info;
    }

    List<JsonNode> find(String tenant,String condition,Object... args){
        var params=new ArrayList<Object>();
        params.add(tenant);
        Collections.addAll(params,args);
        return db.query("select payload from golden where tenant=? "+condition,(rs,i)->{
            try{return Merge.json.readTree(rs.getString(1));}
            catch(Exception ex){throw new IllegalStateException();}
        },params.toArray());
    }
}
