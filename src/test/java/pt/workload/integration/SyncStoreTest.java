package pt.workload.integration;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pt.workload.integration.sync.SyncStore;

import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class SyncStoreTest {
    @Test
    void survivesRestartAndIsolatesVersionSourceAndForcedRefresh(@TempDir Path path) throws Exception {
        var day = Duration.ofDays(1);
        var value = JsonNodeFactory.instance.objectNode().put("id", 1);
        try (var db = new SyncStore(path, "jira|a", day, false)) {
            db.save("A-1", "r1", value);
        }
        try (var db = new SyncStore(path, "jira|b", day, false)) {
            assertNull(db.find("A-1", "r1"));
        }
        try (var db = new SyncStore(path, "jira|a", day, false)) {
            assertEquals(value, db.find("A-1", "r1"));
            assertNull(db.find("A-1", ""));
            assertNull(db.find("A-1", "r2"));
            db.save("A-1", "r2", value);
            assertNull(db.find("A-1", "r1"));
        }
        try (var db = new SyncStore(path, "jira|a", day, true)) {
            assertNull(db.find("A-1", "r2"));
        }
    }
}
