package io.github.jvpgjava.teamgrando.media.application.port.out;

import java.io.InputStream;

public interface PrivateStoragePort {

    void putQuarantine(String storageKey, byte[] content);

    void promoteToReady(String storageKey);

    InputStream openReadyRange(String storageKey, long startInclusive, long length);

    void deleteFromQuarantine(String storageKey);

    void deleteFromReady(String storageKey);
}
