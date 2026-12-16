package app;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** The REST API with only the SRD pack and the file store. */
@SpringBootTest(properties = {"rules.packs=srd", "store=file"})
@AutoConfigureMockMvc
class AppTest {
  @TempDir static Path dir;
  @DynamicPropertySource static void data(DynamicPropertyRegistry r) { r.add("data.dir", dir::toString); }
  @Autowired MockMvc mvc;

  @Test void rulesHoldOnlyTheSrd() throws Exception {
    mvc.perform(get("/api/rules")).andExpect(status().isOk())
      .andExpect(jsonPath("$._packs.length()").value(1))
      .andExpect(jsonPath("$._packs[0].id").value("srd"))
      .andExpect(jsonPath("$['classes/wizard'].subclasses.evocation.name").exists())
      .andExpect(jsonPath("$['spells/level-3'][?(@.name == 'Fireball')]").isNotEmpty());
  }

  @Test void aCharacterIsSavedReadAndDeleted() throws Exception {
    mvc.perform(put("/api/characters/abc-1").contentType("application/json").content("{\"id\":\"abc-1\",\"name\":\"Mira\"}")).andExpect(status().isOk());
    mvc.perform(get("/api/characters/abc-1")).andExpect(jsonPath("$.name").value("Mira"));
    mvc.perform(get("/api/characters")).andExpect(jsonPath("$.length()").value(1));
    assertTrue(dir.resolve("abc-1.json").toFile().exists());
    mvc.perform(delete("/api/characters/abc-1")).andExpect(status().isOk());
    mvc.perform(get("/api/characters/abc-1")).andExpect(status().isNotFound());
  }
}
