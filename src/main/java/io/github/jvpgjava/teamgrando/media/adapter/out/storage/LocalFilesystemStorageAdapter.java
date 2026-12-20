package io.github.jvpgjava.teamgrando.media.adapter.out.storage;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.media.application.port.out.PrivateStoragePort;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;

public class LocalFilesystemStorageAdapter implements PrivateStoragePort {

    private static final Pattern SAFE_STORAGE_KEY = Pattern.compile("^[a-z0-9_/-]{8,160}$");

    private final Path quarantineRoot;
    private final Path readyRoot;

    public LocalFilesystemStorageAdapter(Path mediaRoot) {
        Path normalizedRoot = mediaRoot.toAbsolutePath().normalize();
        this.quarantineRoot = normalizedRoot.resolve("quarantine").normalize();
        this.readyRoot = normalizedRoot.resolve("ready").normalize();
        try {
            Files.createDirectories(quarantineRoot);
            Files.createDirectories(readyRoot);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Unable to initialize private media directories under " + normalizedRoot, ex);
        }
    }

    @Override
    public void putQuarantine(String storageKey, byte[] content) {
        Path target = resolveSafePath(quarantineRoot, storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(
                    target,
                    content,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist quarantined media object", ex);
        }
    }

    @Override
    public void promoteToReady(String storageKey) {
        Path source = resolveSafePath(quarantineRoot, storageKey);
        Path target = resolveSafePath(readyRoot, storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to promote media object from quarantine", ex);
        }
    }

    @Override
    public InputStream openReadyRange(String storageKey, long startInclusive, long length) {
        Path file = resolveSafePath(readyRoot, storageKey);
        if (!Files.isRegularFile(file)) {
            throw new MediaException(
                    ErrorCode.RESOURCE_NOT_FOUND,
                    "Objeto de mídia não encontrado no armazenamento.");
        }
        try {
            FileChannel channel = FileChannel.open(file, StandardOpenOption.READ);
            channel.position(startInclusive);
            return new BoundedChannelInputStream(channel, length);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to open media range stream", ex);
        }
    }

    @Override
    public void deleteFromQuarantine(String storageKey) {
        deleteQuietly(resolveSafePath(quarantineRoot, storageKey));
    }

    @Override
    public void deleteFromReady(String storageKey) {
        deleteQuietly(resolveSafePath(readyRoot, storageKey));
    }

    private Path resolveSafePath(Path baseDir, String storageKey) {
        if (storageKey == null
                || !SAFE_STORAGE_KEY.matcher(storageKey).matches()
                || storageKey.contains("..")
                || storageKey.startsWith("/")) {
            throw new MediaException(
                    ErrorCode.VALIDATION_ERROR, "Chave de armazenamento inválida.");
        }
        Path resolved = baseDir.resolve(storageKey).toAbsolutePath().normalize();
        if (!resolved.startsWith(baseDir)) {
            throw new MediaException(
                    ErrorCode.VALIDATION_ERROR,
                    "Acesso fora do diretório privado de mídia negado.");
        }
        return resolved;
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to delete media file", ex);
        }
    }

    private static final class BoundedChannelInputStream extends InputStream {

        private final FileChannel channel;
        private long remaining;

        BoundedChannelInputStream(FileChannel channel, long length) {
            this.channel = channel;
            this.remaining = length;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int count = read(one, 0, 1);
            return count == -1 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] buffer, int off, int len) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int toRead = (int) Math.min(len, remaining);
            int bytesRead = channel.read(ByteBuffer.wrap(buffer, off, toRead));
            if (bytesRead <= 0) {
                return -1;
            }
            remaining -= bytesRead;
            return bytesRead;
        }

        @Override
        public void close() throws IOException {
            channel.close();
        }
    }
}
