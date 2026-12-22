package pt.workload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("gitlab")
public record GitLabProperties(
  String baseUrl,
  Secret token,
  String project,
  int mergeRequestId
) {}
