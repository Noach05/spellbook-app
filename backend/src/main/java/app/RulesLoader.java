package app;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * Loads rule packs (rules/srd, rules/expanded, ...) and merges them into one map for the frontend.
 * Folder layout per pack: class/, subclass/, spells/, races/, feats/, backgrounds/, skills/, pack.json (see rules/SCHEMA.md).
 * Output keys: "classes/<name>", "spells/level-N", "races", "feats", "backgrounds", "skills", "_packs".
 * Packs are applied in the configured order; a later pack replaces an earlier record with the same name.
 */
class RulesLoader {
  private final Path root; private final ObjectMapper om; private final List<String> packs;
  RulesLoader(Path root, ObjectMapper om, List<String> packs) { this.root = root; this.om = om; this.packs = packs; }

  Map<String, JsonNode> load() throws IOException {
    Map<String, JsonNode> out = new TreeMap<>();
    List<Path> dirs = new ArrayList<>();
    ArrayNode info = om.createArrayNode();
    for (String p : packs) {
      Path d = root.resolve(p);
      if (!Files.isDirectory(d)) continue;
      dirs.add(d);
      Path meta = d.resolve("pack.json");
      ObjectNode m = Files.exists(meta) ? (ObjectNode) om.readTree(meta.toFile()) : om.createObjectNode();
      if (!m.has("id")) m.put("id", p);
      info.add(m);
    }
    for (Path d : dirs) for (Path f : files(d.resolve("class"))) {          // 1. classes (first pack wins)
      ObjectNode c = (ObjectNode) om.readTree(f.toFile()); c.put("pack", d.getFileName().toString());
      out.putIfAbsent("classes/" + base(f), c);
    }
    for (Path d : dirs) for (Path f : files(d.resolve("subclass"))) {       // 2. subclasses attach to their class
      ObjectNode s = (ObjectNode) om.readTree(f.toFile());
      ObjectNode c = (ObjectNode) out.get("classes/" + s.path("class").asText());
      if (c == null) continue;
      ObjectNode subs = c.has("subclasses") ? (ObjectNode) c.get("subclasses") : c.putObject("subclasses");
      String id = s.get("id").asText(); s.remove("class"); s.remove("id"); s.put("pack", d.getFileName().toString());
      subs.set(id, s);
    }
    for (Path d : dirs) {                                                    // 3. everything else is a list of records
      try (Stream<Path> cats = Files.list(d)) {
        for (Path cat : cats.filter(Files::isDirectory).sorted().toList()) {
          String name = cat.getFileName().toString();
          if (name.equals("class") || name.equals("subclass")) continue;
          for (Path f : files(cat)) merge(out, name.equals("spells") ? "spells/" + base(f) : base(f), (ArrayNode) om.readTree(f.toFile()), d.getFileName().toString());
        }
      }
    }
    out.put("_packs", info);
    return out;
  }

  private void merge(Map<String, JsonNode> out, String key, ArrayNode in, String pack) {
    ArrayNode cur = (ArrayNode) out.computeIfAbsent(key, k -> om.createArrayNode());
    for (JsonNode e : in) {
      ObjectNode o = (ObjectNode) e; o.put("pack", pack);
      for (int i = 0; i < cur.size(); i++) if (cur.get(i).path("name").asText().equals(o.path("name").asText())) { cur.remove(i); break; }
      cur.add(o);
    }
  }
  private List<Path> files(Path dir) throws IOException {
    if (!Files.isDirectory(dir)) return List.of();
    try (Stream<Path> s = Files.list(dir)) {
      return s.filter(f -> f.toString().endsWith(".json") && !f.getFileName().toString().startsWith("_")).sorted().toList();
    }
  }
  private String base(Path f) { return f.getFileName().toString().replaceAll("\\.json$", ""); }
}
