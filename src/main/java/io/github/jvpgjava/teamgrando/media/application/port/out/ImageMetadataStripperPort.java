package io.github.jvpgjava.teamgrando.media.application.port.out;

public interface ImageMetadataStripperPort {

    byte[] stripMetadata(byte[] content, String mimeType);
}
