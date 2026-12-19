package io.github.jvpgjava.teamgrando.identity.application.port.out;

import java.time.Duration;

public interface AuthThrottlePort {

    void checkAllowed(String scope, String key, int maxAttempts, Duration window);

    void recordFailure(String scope, String key, Duration window);

    void reset(String scope, String key);
}
