package pt.workload.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SecretTest {
    @Test
    void bindsTokensAndMasksTheirTextAndJsonRepresentations() {
        var binder = new Binder(new MapConfigurationPropertySource(Map.of(
                "jira.token", "jira-example", "gitlab.token", "gitlab-example")));
        var jira = binder.bind("jira", JiraProperties.class).get();
        var gitlab = binder.bind("gitlab", GitLabProperties.class).get();

        assertThat(jira.token().value()).isEqualTo("jira-example");
        assertThat(gitlab.token().value()).isEqualTo("gitlab-example");
        var mapper = new ObjectMapper();
        for (var properties : new Object[]{jira, gitlab}) {
            assertThat(properties.toString()).contains("token=********").doesNotContain("jira-example", "gitlab-example");
            assertThat(mapper.valueToTree(properties).path("token").asText()).isEqualTo("********");
        }
    }

    @Test
    void preservesEmptyTokenForMissingCredentialChecks() {
        var binder = new Binder(new MapConfigurationPropertySource(Map.of("jira.token", "")));
        assertThat(binder.bind("jira", JiraProperties.class).get().token().value()).isEmpty();
    }
}
