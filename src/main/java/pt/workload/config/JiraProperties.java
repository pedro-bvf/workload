package pt.workload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jira")
public record JiraProperties(
  String baseUrl,
  String cloudId,
  String email,
  Secret token,
  String issueKey
) {}
