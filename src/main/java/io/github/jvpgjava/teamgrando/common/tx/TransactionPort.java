package io.github.jvpgjava.teamgrando.common.tx;

import java.util.function.Supplier;

public interface TransactionPort {

    <T> T executeInTransaction(Supplier<T> action);

    default void runInTransaction(Runnable action) {
        executeInTransaction(() -> {
            action.run();
            return null;
        });
    }
}
