package app;

import com.fasterxml.jackson.databind.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** REST API. Run from /backend (paths are relative). Dev server: :8080, the PWA (pwa/) proxies /api. */
@SpringBootApplication
@RestController
@RequestMapping("/api")
public class App {
  public static void main(String[] a) { SpringApplication.run(App.class, a); }

  private final ObjectMapper om = new ObjectMapper();
  // Storage chosen by property: store=file (default) or store=db (H2 file database)
  private final CharacterStore store;
  private final RulesLoader loader;
  public App(@org.springframework.beans.factory.annotation.Value("${store:file}") String mode,
             @org.springframework.beans.factory.annotation.Value("${rules.packs:srd,expanded}") String packs,
             @org.springframework.beans.factory.annotation.Value("${rules.dir:../rules}") String rulesDir,
             @org.springframework.beans.factory.annotation.Value("${data.dir:data/characters}") String dataDir,
             org.springframework.jdbc.core.JdbcTemplate jdbc) {
    store = mode.equals("db") ? new JdbcCharacterStore(jdbc, om) : new FileCharacterStore(Path.of(dataDir), om);
    loader = new RulesLoader(Path.of(rulesDir), om, Arrays.asList(packs.split("\s*,\s*")));
  }

  /** Merged rules from all configured packs (see rules/SCHEMA.md). */
  @GetMapping("/rules")
  public Map<String, JsonNode> rules() throws IOException { return loader.load(); }

  @GetMapping("/characters") public List<JsonNode> list() { return store.all(); }

  @GetMapping("/characters/{id}")
  public ResponseEntity<JsonNode> get(@PathVariable String id) {
    return store.get(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
  }

  @PutMapping("/characters/{id}")
  public JsonNode save(@PathVariable String id, @RequestBody JsonNode c) { store.save(id, c); return c; }

  @DeleteMapping("/characters/{id}")
  public void delete(@PathVariable String id) { store.delete(id); }
}
