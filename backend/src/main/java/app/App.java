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

/** REST API. Run from /backend (paths are relative). Dev server: :8080, frontend proxies /api. */
@SpringBootApplication
@RestController
@RequestMapping("/api")
public class App {
  public static void main(String[] a) { SpringApplication.run(App.class, a); }

  private final ObjectMapper om = new ObjectMapper();
  // Storage chosen by property: store=file (default) or store=db (H2 file database)
  private final CharacterStore store;
  public App(@org.springframework.beans.factory.annotation.Value("${store:file}") String mode, org.springframework.jdbc.core.JdbcTemplate jdbc) {
    store = mode.equals("db") ? new JdbcCharacterStore(jdbc, om) : new FileCharacterStore(Path.of("data/characters"), om);
  }
  private final Path rulesDir = Path.of("rules");

  /** All rule files as one map, keyed by relative path without extension, e.g. "classes/wizard", "spells/level-1". */
  @GetMapping("/rules")
  public Map<String, JsonNode> rules() throws IOException {
    Map<String, JsonNode> out = new TreeMap<>();
    try (Stream<Path> s = Files.walk(rulesDir)) {
      for (Path p : s.filter(f -> f.toString().endsWith(".json")).toList()) {
        String key = rulesDir.relativize(p).toString().replace('\\', '/').replaceAll("\\.json$", "");
        out.put(key, om.readTree(p.toFile()));
      }
    }
    return out;
  }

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
