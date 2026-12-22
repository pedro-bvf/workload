package pt.workload.model.summary;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoadSignalEnumTest {
    @ParameterizedTest
    @EnumSource(LoadSignalEnum.class)
    void serializesAsCode(LoadSignalEnum signal) {
        assertEquals(signal.name(), new ObjectMapper().valueToTree(signal).asText());
    }
}
