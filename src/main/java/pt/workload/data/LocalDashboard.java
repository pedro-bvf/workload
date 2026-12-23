package pt.workload.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Pattern;

/** Projeção local para leitura durante a sincronização, sem abrir a base H2 no servidor. */
public final class LocalDashboard {
    private static final Pattern USER = Pattern.compile("[a-z0-9_][a-z0-9_.-]{0,254}");
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path directory;

    public LocalDashboard(Path root) {
        directory = root.resolve("dashboard");
    }

    public List<String> users() throws IOException {
        if (!Files.isDirectory(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5)).filter(USER.asMatchPredicate()).sorted().toList();
        }
    }

    public JsonNode read(String username) throws IOException {
        Path file = file(username);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return JSON.createObjectNode();
        return JSON.readTree(file.toFile());
    }

    // Os escritores já detêm o bloqueio da base local durante a sincronização.
    public void publish(String username, String service, Instant synced, Map<String, ?> months, boolean partial)
            throws IOException {
        Files.createDirectories(directory);
        var data = read(username).deepCopy();
        for (var month : months.entrySet()) {
            String key = YearMonth.parse(month.getKey()).toString();
            var source = data.withObject("/" + key).putObject(service);
            source.put("synced", synced.toString()).put("partial", partial);
            source.set("items", JSON.valueToTree(month.getValue()));
        }
        Path temp = Files.createTempFile(directory, "activity-", ".tmp");
        try {
            JSON.writeValue(temp.toFile(), data);
            Files.move(temp, file(username), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private Path file(String username) {
        String name = username.toLowerCase(Locale.ROOT);
        if (!USER.matcher(name).matches()) throw new IllegalArgumentException("Username inválido");
        return directory.resolve(name + ".json");
    }
}
