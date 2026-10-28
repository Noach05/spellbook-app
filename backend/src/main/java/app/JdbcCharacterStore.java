package app;

import com.fasterxml.jackson.databind.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.io.IOException;
import java.util.*;

/** Database implementation (H2 file DB). Change the JDBC URL in application.properties for Postgres etc. */
class JdbcCharacterStore implements CharacterStore {
  private final JdbcTemplate j; private final ObjectMapper om;
  JdbcCharacterStore(JdbcTemplate j, ObjectMapper om) {
    this.j = j; this.om = om;
    j.execute("create table if not exists characters(id varchar(64) primary key, data clob not null)");
  }
  private JsonNode parse(String s) { try { return om.readTree(s); } catch (IOException e) { throw new RuntimeException(e); } }
  public List<JsonNode> all() { return j.query("select data from characters", (rs, i) -> parse(rs.getString(1))); }
  public Optional<JsonNode> get(String id) { return j.query("select data from characters where id=?", (rs, i) -> parse(rs.getString(1)), id).stream().findFirst(); }
  public void save(String id, JsonNode c) { j.update("merge into characters(id,data) key(id) values(?,?)", id, c.toString()); }
  public void delete(String id) { j.update("delete from characters where id=?", id); }
}
