package io.github.jvpgjava.teamgrando.media.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.media.adapter.in.web.dto.v1.AssetMetadataResponse;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import org.springframework.stereotype.Component;

@Component
public class MediaHttpMapper {

    public AssetMetadataResponse toMetadataResponse(MediaAssetUseCase.AssetMetadataResult result) {
        return new AssetMetadataResponse(
                result.assetId(),
                result.ownerId(),
                result.kind().name(),
                result.status().name(),
                result.visibility().name(),
                result.mimeType(),
                result.sizeBytes(),
                result.sha256(),
                result.rejectionReason(),
                result.createdAt(),
                result.retentionUntil());
    }

    public ByteRange parseRangeHeader(String rangeHeader) {
        if (rangeHeader == null || rangeHeader.isBlank()) {
            return new ByteRange(null, null);
        }
        String trimmed = rangeHeader.trim();
        if (!trimmed.startsWith("bytes=")) {
            throw new MediaException(
                    ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE, "Cabeçalho Range inválido.");
        }
        String spec = trimmed.substring("bytes=".length());
        if (spec.contains(",")) {
            throw new MediaException(
                    ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE,
                    "Múltiplos intervalos Range não são suportados.");
        }
        String[] parts = spec.split("-", 2);
        if (parts.length != 2 || parts[0].isBlank()) {
            throw new MediaException(
                    ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE, "Formato de Range inválido.");
        }
        try {
            long start = Long.parseLong(parts[0].trim());
            Long end = parts[1].isBlank() ? null : Long.parseLong(parts[1].trim());
            return new ByteRange(start, end);
        } catch (NumberFormatException ex) {
            throw new MediaException(
                    ErrorCode.REQUESTED_RANGE_NOT_SATISFIABLE,
                    "Valores numéricos de Range inválidos.");
        }
    }

    public String extensionForMime(String mimeType) {
        return switch (mimeType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "application/pdf" -> "pdf";
            case "video/mp4" -> "mp4";
            default -> "bin";
        };
    }

    public record ByteRange(Long start, Long end) {}
}
