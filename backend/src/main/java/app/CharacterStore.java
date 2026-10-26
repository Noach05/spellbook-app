package app;

import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** Persistence boundary. Implement this for a database and swap it in App.java. */
interface CharacterStore {
  List<JsonNode> all();
  Optional<JsonNode> get(String id);
  void save(String id, JsonNode character);
  void delete(String id);
}

/** One JSON text file per character in data/characters/{id}.json. */
class FileCharacterStore implements CharacterStore {
  private final Path dir; private final ObjectMapper om;
  FileCharacterStore(Path dir, ObjectMapper om) {
    this.dir = dir; this.om = om;
    try { Files.createDirectories(dir); } catch (IOException e) { throw new RuntimeException(e); }
  }
  private Path file(String id) {
    if (!id.matches("[A-Za-z0-9-]+")) throw new IllegalArgumentException("bad id");
    return dir.resolve(id + ".json");
  }
  public List<JsonNode> all() {
    try (Stream<Path> s = Files.list(dir)) {
      return s.filter(p -> p.toString().endsWith(".json")).map(p -> {
        try { return om.readTree(p.toFile()); } catch (IOException e) { throw new RuntimeException(e); }
      }).collect(Collectors.toList());
    } catch (IOException e) { throw new RuntimeException(e); }
  }
  public Optional<JsonNode> get(String id) {
    try { Path f = file(id); return Files.exists(f) ? Optional.of(om.readTree(f.toFile())) : Optional.empty(); }
    catch (IOException e) { throw new RuntimeException(e); }
  }
  public void save(String id, JsonNode c) {
    try { om.writerWithDefaultPrettyPrinter().writeValue(file(id).toFile(), c); } catch (IOException e) { throw new RuntimeException(e); }
  }
  public void delete(String id) { try { Files.deleteIfExists(file(id)); } catch (IOException e) { throw new RuntimeException(e); } }
}
