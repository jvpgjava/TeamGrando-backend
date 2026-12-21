package io.github.jvpgjava.teamgrando.habit.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface HabitAccessPort {

    boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now);
}
