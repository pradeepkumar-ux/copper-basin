package aco;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE","API_KEY=one","SECOND_KEY=two"})
@AutoConfigureMockMvc
class ApiTest {
    @Autowired MockMvc mvc;
    @Test void isolation() throws Exception {
        mvc.perform(get("/api/status")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ingest").header("Authorization","Bearer one"))
            .andExpect(jsonPath("$.golden_count").value(112));
        String body=mvc.perform(post("/api/search").header("Authorization","Bearer one")
            .contentType("application/json").content("{}")).andReturn().getResponse().getContentAsString();
        String request=Merge.json.createObjectNode().put("id",Merge.json.readTree(body).get(0).get("id").asText()).toString();
        for(String key:new String[]{"one","two"})
            mvc.perform(post("/api/lookup").header("Authorization","Bearer "+key)
                .contentType("application/json").content(request))
                .andExpect(status().is(key.equals("one")?200:404));
    }
}
