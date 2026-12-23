package pt.workload.integration.gitlab;

import org.junit.jupiter.api.Test;
import pt.workload.config.GitLabProperties;
import pt.workload.config.Secret;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static pt.workload.integration.StubHttpClient.responses;

class GitLabServiceTest {
    private final GitLabProperties properties = new GitLabProperties(
            "https://gitlab.example.org/api/v4/", new Secret("test"), "team/app", 8);

    @Test
    void checksGitLabAuthorAndExactIssueReference() throws Exception {
        String base = "https://gitlab.example.org/api/v4/";
        var http = responses(Map.of(
                base + "user", "{\"id\":12,\"username\":\"demo\"}",
                base + "projects/team%2Fapp/merge_requests/8", """
                    {"iid":8,"author":{"id":12},"source_branch":"feat/TEST-10"}"""));
        var gitlab = new GitLabService(new GitLabClient(http, properties));
        long id = gitlab.currentUser().id();
        var mr = gitlab.mergeRequest("team/app", 8, id, "TEST-10");
        assertTrue(mr.authoredByAccount());
        assertTrue(mr.referencesIssue());
        assertFalse(gitlab.mergeRequest("team/app", 8, id, "TEST-1").referencesIssue());
    }

    @Test
    void resolvesTargetByUsernameWithoutChangingCredentials() throws Exception {
        var http = responses(Map.of("https://gitlab.example.org/api/v4/users?username=ana", """
                [{"id":45,"username":"Ana"}]"""));
        var gitlab = new GitLabService(new GitLabClient(http, properties));
        assertEquals(45, gitlab.userByUsername("ana").id());
    }

    @Test
    void rejectsUnknownOrAmbiguousGitLabUsername() {
        for (String matches : new String[]{"[]", """
                [{"id":12,"username":"ana2"}]""", """
                [{"id":12,"username":"ana"},{"id":13,"username":"ana"}]"""}) {
            var http = responses(Map.of("https://gitlab.example.org/api/v4/users?username=ana", matches));
            var gitlab = new GitLabService(new GitLabClient(http, properties));
            assertThrows(IOException.class, () -> gitlab.userByUsername("ana"));
        }
    }
}
