package io.github.jvpgjava.teamgrando.media.domain.service;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class MagicBytesValidator {

    private MagicBytesValidator() {}

    public static void validateSafeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return;
        }
        if (originalFilename.contains("..")
                || originalFilename.contains("/")
                || originalFilename.contains("\\")
                || originalFilename.indexOf('\0') >= 0) {
            throw new MediaException(
                    ErrorCode.VALIDATION_ERROR,
                    "Nome de arquivo inválido ou tentativa de path traversal detectada.");
        }
    }

    public static String detectAndValidateMime(
            byte[] content, String declaredMimeType, AssetKind kind) {
        if (content == null || content.length < 4) {
            throw new MediaException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    "Conteúdo do arquivo é inválido ou insuficiente para verificação.");
        }
        if (isDangerousActivePayload(content)) {
            throw new MediaException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    "Formato de arquivo ativo, executável ou compactado não permitido.");
        }

        String detected = detectMimeFromMagicBytes(content);
        if (detected == null) {
            throw new MediaException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    "Tipo de arquivo não suportado ou assinatura binária inválida.");
        }
        if (!kind.allowsMimeType(detected)) {
            throw new MediaException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    "O tipo real do arquivo (" + detected + ") não é permitido para " + kind + ".");
        }
        if (declaredMimeType != null && !declaredMimeType.isBlank()) {
            String normalizedDeclared = normalizeMime(declaredMimeType);
            if (!"application/octet-stream".equals(normalizedDeclared)
                    && !detected.equals(normalizedDeclared)) {
                throw new MediaException(
                        ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                        "Content-Type declarado não corresponde à assinatura real do arquivo.");
            }
        }
        return detected;
    }

    public static String detectMimeFromMagicBytes(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "image/png";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'E'
                && bytes[10] == 'B'
                && bytes[11] == 'P') {
            return "image/webp";
        }
        if (bytes.length >= 5
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F'
                && bytes[4] == '-') {
            return "application/pdf";
        }
        if (bytes.length >= 12
                && bytes[4] == 'f'
                && bytes[5] == 't'
                && bytes[6] == 'y'
                && bytes[7] == 'p') {
            return "video/mp4";
        }
        return null;
    }

    private static boolean isDangerousActivePayload(byte[] bytes) {
        // ELF executable, Windows PE/MZ, ZIP/Office archive
        if (bytes.length >= 4
                && bytes[0] == 0x7F
                && bytes[1] == 'E'
                && bytes[2] == 'L'
                && bytes[3] == 'F') {
            return true;
        }
        if (bytes[0] == 'M' && bytes[1] == 'Z') {
            return true;
        }
        if (bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 0x03 && bytes[3] == 0x04) {
            return true;
        }
        String head =
                new String(bytes, 0, Math.min(bytes.length, 256), StandardCharsets.ISO_8859_1)
                        .trim()
                        .toLowerCase(Locale.ROOT);
        return head.startsWith("<svg")
                || head.startsWith("<?xml")
                || head.startsWith("<!doctype html")
                || head.startsWith("<html")
                || head.startsWith("<script");
    }

    private static String normalizeMime(String mime) {
        int semicolon = mime.indexOf(';');
        String base = semicolon >= 0 ? mime.substring(0, semicolon) : mime;
        return base.trim().toLowerCase(Locale.ROOT);
    }
}
