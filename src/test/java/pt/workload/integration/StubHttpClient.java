package pt.workload.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import pt.workload.config.HttpProperties;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class StubHttpClient {
    private StubHttpClient() {}

    public static JsonHttpClient responses(Map<String, String> responses) {
        var mapper = new ObjectMapper();
        return new JsonHttpClient(mapper, new HttpProperties(Duration.ofSeconds(1), Duration.ofSeconds(1))) {
            @Override
            public JsonNode get(HttpRequest.Builder builder, String required) throws IOException {
                var request = builder.build();
                String uri = request.uri().toString();
                assertTrue(responses.containsKey(uri), uri);
                if (uri.startsWith("https://jira.example.org/")) {
                    String encoded = Base64.getEncoder().encodeToString("demo@example.org:test".getBytes(StandardCharsets.UTF_8));
                    assertEquals("Basic " + encoded, request.headers().firstValue("Authorization").orElseThrow());
                } else {
                    assertEquals("test", request.headers().firstValue("PRIVATE-TOKEN").orElseThrow());
                }
                var response = mapper.readTree(responses.get(uri));
                assertTrue(response.hasNonNull(required));
                return response;
            }
        };
    }
}
