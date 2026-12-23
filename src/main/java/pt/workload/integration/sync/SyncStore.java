package pt.workload.integration.sync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.*;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** One authenticated source per session. Each completed resource is an atomic checkpoint. */
public final class SyncStore implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Connection db;
    private final String source;
    private final Instant earliest;
    private final boolean full;
    private int reused;
    private int written;

    public SyncStore(Path directory, String source, Duration maxAge, boolean full) throws IOException, SQLException {
        this.source = Objects.requireNonNull(source);
        this.full = full;
        this.earliest = Instant.now().minus(maxAge);
        Path path = directory.toAbsolutePath().normalize();
        if (path.toString().contains(";")) throw new IllegalArgumentException("Diretório inválido");
        if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createDirectories(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        } else {
            Files.createDirectories(path);
        }
        db = DriverManager.getConnection("jdbc:h2:file:" + path.resolve("activity") + ";TRACE_LEVEL_FILE=0");
        try (var statement = db.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS activity_snapshot (
                        source_id VARCHAR NOT NULL, resource_id VARCHAR NOT NULL, revision VARCHAR NOT NULL,
                        fetched_at BIGINT NOT NULL, payload CLOB NOT NULL,
                        PRIMARY KEY(source_id, resource_id))
                    """);
        } catch (SQLException e) {
            db.close();
            throw e;
        }
    }

    public synchronized JsonNode find(String resource, String revision) {
        if (full || revision.isBlank()) return null;
        try (var query = db.prepareStatement("""
                SELECT payload FROM activity_snapshot WHERE source_id=? AND resource_id=?
                AND revision=? AND fetched_at>=?
                """)) {
            query.setString(1, source);
            query.setString(2, resource);
            query.setString(3, revision);
            query.setLong(4, earliest.toEpochMilli());
            try (var rows = query.executeQuery()) {
                if (!rows.next()) return null;
                JsonNode result = JSON.readTree(rows.getString(1));
                reused++;
                return result;
            }
        } catch (SQLException | IOException e) {
            throw new IllegalStateException("Falha ao consultar a base local", e);
        }
    }

    public synchronized void save(String resource, String revision, JsonNode payload) {
        try (var query = db.prepareStatement("""
                MERGE INTO activity_snapshot (source_id, resource_id, revision, fetched_at, payload)
                KEY(source_id, resource_id) VALUES (?, ?, ?, ?, ?)
                """)) {
            query.setString(1, source);
            query.setString(2, resource);
            query.setString(3, revision);
            query.setLong(4, System.currentTimeMillis());
            query.setString(5, JSON.writeValueAsString(payload));
            query.executeUpdate();
            written++;
        } catch (SQLException | IOException e) {
            throw new IllegalStateException("Falha ao atualizar a base local", e);
        }
    }

    public String summary() {
        return "Sincronização local · recursos reutilizados " + reused + " · atualizados " + written;
    }

    @Override
    public void close() throws SQLException {
        db.close();
    }
}
