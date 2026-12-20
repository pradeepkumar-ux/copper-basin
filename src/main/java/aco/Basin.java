package aco;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Map;

@SpringBootApplication
@RestController
public class Basin {
    final JdbcTemplate db;
    Basin(JdbcTemplate db){ this.db=db; }
    public static void main(String[] args){SpringApplication.run(Basin.class,args);}
    @GetMapping("/health") Map<String,String> health(){return Map.of("status","UP");}
    @GetMapping("/ready") Map<String,String> ready(){db.queryForObject("select 1",Integer.class);return health();}
}
