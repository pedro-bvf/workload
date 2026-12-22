package pt.workload.integration.jira.model;

import java.util.List;
import java.util.Map;

public record JiraIssue(String key, String status, boolean assignedToAccount,
                        Map<String, String> fields, List<JiraCustomField> customFields) {}
