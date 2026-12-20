package aco;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MergeTest {
    List<JsonNode> files=new ArrayList<>();
    MergeTest() throws Exception {
        for(String n:List.of("members_page_1","members_page_2","members_page_3","recent_claims"))
            files.add(Merge.json.readTree(Path.of("fixtures",n+".json").toFile()));
    }
    @Test void replay() {
        var original=Merge.build(files);
        assertEquals(115,original.raw());
        assertEquals(112,original.people().size());
        assertEquals(4,original.closed());
        assertEquals(2,original.people().stream().filter(n->n.get("open_gaps").isEmpty()).count());
        Collections.reverse(files);
        for(JsonNode f:List.copyOf(files)){
            files.add(f);
            assertEquals(original,Merge.build(files));
        }
    }
    @Test void incomplete(){
        files.remove(1);
        assertThrows(IllegalArgumentException.class,()->Merge.build(files));
    }
    @Test void oldOptOutWins(){
        var rows=(ArrayNode)files.get(0).get("data");
        ObjectNode older=rows.get(0).deepCopy();
        older.put("last_contact_at","2020-01-01T00:00:00Z");
        older.withObject("/contact_prefs").put("do_not_contact",true);
        ((ArrayNode)files.get(2).get("data")).add(older);
        var person=Merge.build(files).people().stream().filter(n->n.get("member_key").equals(older.get("member_key"))).findFirst().orElseThrow();
        assertEquals(rows.get(0).get("last_contact_at"),person.get("last_contact_at"));
        assertTrue(person.at("/contact_prefs/do_not_contact").asBoolean());
        assertFalse(person.get("eligible").asBoolean());
    }
    @Test void rank(){
        var people=Merge.build(files).people();
        assertEquals(12,people.stream().filter(n->n.at("/contact_prefs/do_not_contact").asBoolean()).count());
        for(var p:people)if(p.get("eligible").asBoolean()){
            assertEquals("active",p.get("enrollment_status").asText());
            assertFalse(p.at("/contact_prefs/do_not_contact").asBoolean());
            assertFalse(p.get("open_gaps").isEmpty());
        }
        var a=people.get(0).deepCopy();
        var b=a.deepCopy();
        a.put("risk_score",10);
        assertTrue(Merge.PRIORITY.compare(a,b)<0);
        b.put("risk_score",10).putNull("last_contact_at");
        a.put("last_contact_at","2026-10-10T00:00:00Z");
        assertTrue(Merge.PRIORITY.compare(b,a)<0);
    }
}
