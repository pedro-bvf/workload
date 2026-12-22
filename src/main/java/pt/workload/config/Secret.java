package pt.workload.config;

import com.fasterxml.jackson.annotation.JsonValue;
import org.springframework.lang.NonNull;

public record Secret(String value) {
    @Override
    @NonNull
    @JsonValue
    public String toString() {
        return "********";
    }
}
