package io.github.jvpgjava.teamgrando.identity.adapter.out.security;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthThrottlePort;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class InMemoryAuthThrottleAdapter implements AuthThrottlePort {

    private final TimeProvider timeProvider;
    private final Map<String, Deque<Instant>> attemptsByBucket = new ConcurrentHashMap<>();

    public InMemoryAuthThrottleAdapter(TimeProvider timeProvider) {
        this.timeProvider = timeProvider;
    }

    @Override
    public void checkAllowed(String scope, String key, int maxAttempts, Duration window) {
        Instant now = timeProvider.now();
        Deque<Instant> bucket = attemptsByBucket.get(bucketKey(scope, key));
        if (bucket == null) {
            return;
        }
        synchronized (bucket) {
            prune(bucket, now.minus(window));
            if (bucket.size() >= maxAttempts) {
                Instant oldest = bucket.peekFirst();
                long retryAfter =
                        oldest != null
                                ? Math.max(
                                        1L, Duration.between(now, oldest.plus(window)).toSeconds())
                                : Math.max(1L, window.toSeconds());
                throw new IdentityException(
                        ErrorCode.RATE_LIMITED,
                        "Muitas tentativas consecutivas. Aguarde antes de tentar novamente.",
                        retryAfter);
            }
        }
    }

    @Override
    public void recordFailure(String scope, String key, Duration window) {
        Instant now = timeProvider.now();
        Deque<Instant> bucket =
                attemptsByBucket.computeIfAbsent(bucketKey(scope, key), k -> new ArrayDeque<>());
        synchronized (bucket) {
            prune(bucket, now.minus(window));
            bucket.addLast(now);
        }
    }

    @Override
    public void reset(String scope, String key) {
        attemptsByBucket.remove(bucketKey(scope, key));
    }

    public void clearAll() {
        attemptsByBucket.clear();
    }

    private static void prune(Deque<Instant> bucket, Instant cutoff) {
        while (!bucket.isEmpty() && !bucket.peekFirst().isAfter(cutoff)) {
            bucket.removeFirst();
        }
    }

    private static String bucketKey(String scope, String key) {
        return scope + "::" + key;
    }
}
