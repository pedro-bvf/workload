package pt.workload.integration.gitlab.model;

public record GitLabMergeRequest(int iid, String state, boolean authoredByAccount,
                                 String created, String merged, boolean referencesIssue) {}
