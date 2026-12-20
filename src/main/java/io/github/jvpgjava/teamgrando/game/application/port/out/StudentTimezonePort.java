package io.github.jvpgjava.teamgrando.game.application.port.out;

import java.time.ZoneId;
import java.util.UUID;

public interface StudentTimezonePort {

    ZoneId resolveTimezone(UUID studentId);
}
