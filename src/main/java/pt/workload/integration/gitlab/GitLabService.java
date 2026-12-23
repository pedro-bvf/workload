package pt.workload.integration.gitlab;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import pt.workload.integration.gitlab.model.GitLabMergeRequest;
import pt.workload.integration.gitlab.model.GitLabUser;

import java.io.IOException;
import java.util.regex.Pattern;

@Service
@Profile("poc")
public class GitLabService {
    private final GitLabClient client;

    public GitLabService(GitLabClient client) {
        this.client = client;
    }

    public GitLabUser currentUser() throws IOException, InterruptedException {
        var user = client.currentUser();
        return new GitLabUser(user.get("id").asLong(), user.path("username").asText());
    }

    public GitLabUser userByUsername(String username) throws IOException, InterruptedException {
        var users = client.usersByUsername(username);
        if (users.size() != 1 || !username.equalsIgnoreCase(users.path(0).path("username").asText())
                || users.path(0).path("id").asLong() <= 0) {
            throw new IOException("Não foi possível confirmar uma única conta GitLab com este username");
        }
        var user = users.get(0);
        return new GitLabUser(user.get("id").asLong(), user.get("username").asText());
    }

    public GitLabMergeRequest mergeRequest(String project, int iid, long userId, String issueKey)
            throws IOException, InterruptedException {
        var mr = client.mergeRequest(project, iid);
        String text = mr.path("title").asText() + " " + mr.path("source_branch").asText()
                + " " + mr.path("description").asText();
        var reference = Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(issueKey) + "(?![0-9])");
        return new GitLabMergeRequest(mr.get("iid").asInt(), mr.path("state").asText(),
                mr.at("/author/id").asLong(-1) == userId, mr.path("created_at").asText("—"),
                mr.path("merged_at").asText("—"), reference.matcher(text).find());
    }
}
