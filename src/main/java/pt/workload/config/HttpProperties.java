package pt.workload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("http")
public record HttpProperties(
  Duration connectTimeout,
  Duration requestTimeout
) {}
