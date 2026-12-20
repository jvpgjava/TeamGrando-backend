package io.github.jvpgjava.teamgrando.notification.application.port.out;

import java.util.Map;

public interface PayloadCodecPort {

    String encode(Map<String, String> payload);

    Map<String, String> decode(String json);
}
