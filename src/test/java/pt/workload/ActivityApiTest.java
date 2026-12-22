package pt.workload;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ActivityApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void servesDashboard() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/atividade"));
        mvc.perform(get("/atividade")).andExpect(forwardedUrl("/activity.html"));
    }

    @Test
    void defaultsToDecember() throws Exception {
        mvc.perform(get("/api/atividade")).andExpect(status().isOk())
                .andExpect(jsonPath("$.detail.month").value("2026-12"))
                .andExpect(jsonPath("$.detail.cutoff").value("2026-12-21"))
                .andExpect(jsonPath("$.detail.completedTasks").value(8))
                .andExpect(jsonPath("$.detail.reviewCount").value(12))
                .andExpect(jsonPath("$.detail.assignedHours").value(112))
                .andExpect(jsonPath("$.detail.capacityHours").value(96))
                .andExpect(jsonPath("$.detail.loadSignal").value("ABOVE_CAPACITY"));
    }

    @Test
    void returnsSelectedMonthAndCompleteYear() throws Exception {
        for (int i = 1; i <= 12; i++) {
            var month = YearMonth.of(2026, i).toString();
            var response = mvc.perform(get("/api/atividade").param("mes", month))
                    .andExpect(status().isOk()).andReturn().getResponse();
            var body = mapper.readTree(response.getContentAsByteArray());
            assertEquals(12, body.path("monthly").size());
            assertEquals(month, body.at("/detail/month").asText());
            assertEquals(body.path("monthly").get(i - 1), body.get("detail"));
        }
    }

    @Test
    void returnsOnlyFieldsRelevantToEachActivityType() throws Exception {
        mvc.perform(get("/api/atividade").param("mes", "2026-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detail.tasks[0].effortHours").isNumber())
                .andExpect(jsonPath("$.detail.tasks[0].hours").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.detail.reviews[0].mergeRequest").isString())
                .andExpect(jsonPath("$.detail.reviews[0].dueDate").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.detail.training[0].hours").isNumber())
                .andExpect(jsonPath("$.detail.training[0].mergeRequest").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.detail..kind").doesNotHaveJsonPath());
    }

    @Test
    void rejectsMalformedAndUnavailableMonths() throws Exception {
        for (var month : new String[]{"outubro", "2026-13", "2027-01"}) {
            mvc.perform(get("/api/atividade").param("mes", month)).andExpect(status().isBadRequest());
        }
    }
}
