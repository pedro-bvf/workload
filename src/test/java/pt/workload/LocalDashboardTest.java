package pt.workload;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pt.workload.data.LocalDashboard;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LocalDashboardTest {
    @TempDir static Path directory;
    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("workload.sync.directory", () -> directory.toString());
    }

    @Test
    void publishesOnlyLocalDataAndKeepsSourcesAndUsersSeparate() throws Exception {
        var data = new LocalDashboard(directory);
        String url = "/api/atividade/real";
        mvc.perform(get(url)).andExpect(content().json("[]"));
        data.publish("Ana", "jira", Instant.EPOCH, Map.of("2026-10", List.of(1), "2026-11", List.of(2)), false);
        data.publish("ana", "gitlab", Instant.EPOCH, Map.of("2026-11", List.of(3)), true);
        data.publish("ana", "jira", Instant.EPOCH, Map.of("2026-11", List.of()), false);
        data.publish("joao", "gitlab", Instant.EPOCH, Map.of("2026-10", List.of(4)), false);
        mvc.perform(get(url)).andExpect(content().json("[\"ana\",\"joao\"]"));
        mvc.perform(get(url).param("user", "ana")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$['2026-10'].jira.items[0]").value(1))
                .andExpect(jsonPath("$['2026-10'].gitlab").doesNotExist())
                .andExpect(jsonPath("$['2026-11'].gitlab.partial").value(true))
                .andExpect(jsonPath("$['2026-11'].jira.items").isEmpty());
        mvc.perform(get(url).param("user","../ana")).andExpect(status().isNotFound());
        mvc.perform(get(url).with(r -> { r.setRemoteAddr("192.0.2.1"); return r; })).andExpect(status().isForbidden());
        assertThrows(IllegalArgumentException.class, () -> data.read("../ana"));
    }
}
