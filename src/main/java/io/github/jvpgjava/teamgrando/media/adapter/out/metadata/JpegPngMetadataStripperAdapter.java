package io.github.jvpgjava.teamgrando.media.adapter.out.metadata;

import io.github.jvpgjava.teamgrando.media.application.port.out.ImageMetadataStripperPort;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class JpegPngMetadataStripperAdapter implements ImageMetadataStripperPort {

    private static final Set<String> PNG_METADATA_CHUNKS =
            Set.of("eXIf", "tEXt", "zTXt", "iTXt", "tIME");

    @Override
    public byte[] stripMetadata(byte[] content, String mimeType) {
        if ("image/jpeg".equals(mimeType)) {
            return stripJpegAppAndCommentSegments(content);
        }
        if ("image/png".equals(mimeType)) {
            return stripPngMetadataChunks(content);
        }
        return content;
    }

    private static byte[] stripJpegAppAndCommentSegments(byte[] data) {
        if (data.length < 4 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) {
            return data;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        out.write(0xFF);
        out.write(0xD8);
        int i = 2;
        while (i + 1 < data.length) {
            if ((data[i] & 0xFF) != 0xFF) {
                out.write(data, i, data.length - i);
                break;
            }
            while (i < data.length && (data[i] & 0xFF) == 0xFF) {
                i++;
            }
            if (i >= data.length) {
                break;
            }
            int marker = data[i++] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                // SOS (Start of Scan) or EOI: copy remaining entropy-coded image bytes verbatim.
                out.write(0xFF);
                out.write(marker);
                if (i < data.length) {
                    out.write(data, i, data.length - i);
                }
                break;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                out.write(0xFF);
                out.write(marker);
                continue;
            }
            if (i + 1 >= data.length) {
                break;
            }
            int length = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
            if (length < 2 || i + length > data.length) {
                out.write(0xFF);
                out.write(marker);
                out.write(data, i, data.length - i);
                break;
            }
            boolean strip = (marker >= 0xE1 && marker <= 0xEF) || marker == 0xFE;
            if (!strip) {
                out.write(0xFF);
                out.write(marker);
                out.write(data, i, length);
            }
            i += length;
        }
        return out.toByteArray();
    }

    private static byte[] stripPngMetadataChunks(byte[] data) {
        if (data.length < 8) {
            return data;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length);
        out.write(data, 0, 8);
        int pos = 8;
        while (pos + 12 <= data.length) {
            int chunkLen = ByteBuffer.wrap(data, pos, 4).getInt();
            if (chunkLen < 0 || pos + 12L + chunkLen > data.length) {
                out.write(data, pos, data.length - pos);
                break;
            }
            String chunkType = new String(data, pos + 4, 4, StandardCharsets.ISO_8859_1);
            int totalChunkBytes = 12 + chunkLen;
            if (!PNG_METADATA_CHUNKS.contains(chunkType)) {
                out.write(data, pos, totalChunkBytes);
            }
            pos += totalChunkBytes;
        }
        return out.toByteArray();
    }
}
