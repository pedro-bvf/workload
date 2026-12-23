package pt.workload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Profile;
import pt.workload.integration.sync.SyncStore;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;

@Profile("poc")
@ConfigurationProperties("workload.sync")
public record SyncProperties(Path directory, Duration maxAge, boolean full) {
    public SyncStore open(String source) throws IOException, SQLException {
        return new SyncStore(directory, source, maxAge, full);
    }
}
