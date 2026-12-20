package io.github.jvpgjava.teamgrando.notification.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.notification.application.port.out.PayloadCodecPort;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class JacksonPayloadCodecAdapter implements PayloadCodecPort {

    private static final TypeReference<Map<String, String>> MAP_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public JacksonPayloadCodecAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String encode(Map<String, String> payload) {
        return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
    }

    @Override
    public Map<String, String> decode(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return objectMapper.readValue(json, MAP_TYPE);
    }
}
