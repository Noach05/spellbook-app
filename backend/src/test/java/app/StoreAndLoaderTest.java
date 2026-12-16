package app;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class StoreAndLoaderTest {
  private final ObjectMapper om = new ObjectMapper();

  @Test void bothStoresBehaveTheSame(@TempDir Path dir) throws Exception {
    var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:test;DB_CLOSE_DELAY=-1", "sa", ""));
    for (CharacterStore s : List.of(new FileCharacterStore(dir, om), new JdbcCharacterStore(db, om))) {
      s.save("a", om.readTree("{\"name\":\"Mira\"}"));
      s.save("a", om.readTree("{\"name\":\"Mira the Wise\"}"));
      assertEquals(1, s.all().size());
      assertEquals("Mira the Wise", s.get("a").orElseThrow().get("name").asText());
      s.delete("a");
      assertTrue(s.get("a").isEmpty());
    }
  }

  @Test void anIdCannotLeaveTheFolder(@TempDir Path dir) {
    var s = new FileCharacterStore(dir, om);
    assertThrows(IllegalArgumentException.class, () -> s.get("../secret"));
    assertThrows(IllegalArgumentException.class, () -> s.delete("a/b"));
  }

  @Test void aLaterPackReplacesTheSameNameAndAddsSubclasses(@TempDir Path dir) throws Exception {
    write(dir, "one/class/wizard.json", "{\"name\":\"Wizard\"}");
    write(dir, "one/feats/feats.json", "[{\"name\":\"Alert\",\"text\":\"old\"},{\"name\":\"Lucky\"}]");
    write(dir, "two/feats/feats.json", "[{\"name\":\"Alert\",\"text\":\"new\"}]");
    write(dir, "two/subclass/wizard-x.json", "{\"id\":\"x\",\"class\":\"wizard\",\"name\":\"X\"}");
    write(dir, "two/subclass/bard-y.json", "{\"id\":\"y\",\"class\":\"bard\",\"name\":\"Y\"}");
    var out = new RulesLoader(dir, om, List.of("one", "two", "missing")).load();
    assertEquals(2, out.get("feats").size());
    JsonNode alert = out.get("feats").get(1);
    assertEquals("new", alert.get("text").asText());
    assertEquals("two", alert.get("pack").asText());
    assertEquals("X", out.get("classes/wizard").at("/subclasses/x/name").asText());
    assertFalse(out.containsKey("classes/bard"));
    assertEquals(2, out.get("_packs").size());
  }

  private static void write(Path dir, String file, String json) throws Exception {
    Path p = dir.resolve(file);
    Files.createDirectories(p.getParent());
    Files.writeString(p, json);
  }
}
