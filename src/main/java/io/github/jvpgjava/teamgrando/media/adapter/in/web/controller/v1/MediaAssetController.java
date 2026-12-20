package io.github.jvpgjava.teamgrando.media.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.media.adapter.in.web.apidocs.v1.MediaAssetApiDocs;
import io.github.jvpgjava.teamgrando.media.adapter.in.web.dto.v1.AssetMetadataResponse;
import io.github.jvpgjava.teamgrando.media.adapter.in.web.mapper.v1.MediaHttpMapper;
import io.github.jvpgjava.teamgrando.media.application.port.in.MediaAssetUseCase;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/assets")
public final class MediaAssetController implements MediaAssetApiDocs {

    private final MediaAssetUseCase mediaAssetUseCase;
    private final MediaHttpMapper mapper;

    public MediaAssetController(MediaAssetUseCase mediaAssetUseCase, MediaHttpMapper mapper) {
        this.mediaAssetUseCase = mediaAssetUseCase;
        this.mapper = mapper;
    }

    @Override
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AssetMetadataResponse> upload(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @RequestParam("kind") AssetKind kind,
            @RequestParam(value = "scope", required = false, defaultValue = "PRIVATE")
                    AssetVisibility visibility,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        byte[] bytes;
        try {
            bytes = file != null ? file.getBytes() : new byte[0];
        } catch (IOException ex) {
            throw new MediaException(
                    ErrorCode.MALFORMED_REQUEST, "Não foi possível ler o arquivo enviado.");
        }
        MediaAssetUseCase.UploadResult result =
                mediaAssetUseCase.upload(
                        new MediaAssetUseCase.UploadCommand(
                                principal.accountId(),
                                idempotencyKey,
                                kind,
                                visibility,
                                file != null ? file.getOriginalFilename() : null,
                                file != null ? file.getContentType() : null,
                                bytes,
                                resolveTraceId(httpRequest)));
        AssetMetadataResponse body = mapper.toMetadataResponse(result.asset());
        if (result.replayed()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.created(URI.create("/api/v1/assets/" + body.assetId())).body(body);
    }

    @Override
    @GetMapping("/{id}")
    public ResponseEntity<AssetMetadataResponse> getMetadata(
            @PathVariable("id") UUID assetId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toMetadataResponse(
                        mediaAssetUseCase.getMetadata(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                assetId)));
    }

    @Override
    @GetMapping("/{id}/download")
    public ResponseEntity<InputStreamResource> download(
            @PathVariable("id") UUID assetId,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        MediaHttpMapper.ByteRange range = mapper.parseRangeHeader(rangeHeader);
        MediaAssetUseCase.AssetDownloadResult download =
                mediaAssetUseCase.openDownload(
                        new MediaAssetUseCase.DownloadCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                assetId,
                                range.start(),
                                range.end()));

        String safeFilename =
                "asset-" + download.assetId() + "." + mapper.extensionForMime(download.mimeType());
        ResponseEntity.BodyBuilder builder =
                ResponseEntity.status(
                                download.partialContent()
                                        ? HttpStatus.PARTIAL_CONTENT
                                        : HttpStatus.OK)
                        .contentType(MediaType.parseMediaType(download.mimeType()))
                        .contentLength(download.contentLength())
                        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                        .header(
                                HttpHeaders.CONTENT_DISPOSITION,
                                ContentDisposition.attachment()
                                        .filename(safeFilename)
                                        .build()
                                        .toString())
                        .header("X-Content-Type-Options", "nosniff")
                        .header(HttpHeaders.CACHE_CONTROL, "private, no-store");
        if (download.partialContent()) {
            builder.header(
                    HttpHeaders.CONTENT_RANGE,
                    "bytes "
                            + download.rangeStart()
                            + "-"
                            + download.rangeEnd()
                            + "/"
                            + download.totalSizeBytes());
        }
        return builder.body(new InputStreamResource(download.stream()));
    }

    @Override
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable("id") UUID assetId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        mediaAssetUseCase.deleteAsset(
                principal.accountId(),
                principal.roles(),
                principal.mfaEnrollmentRequired(),
                assetId,
                resolveTraceId(httpRequest));
        return ResponseEntity.noContent().build();
    }

    private static String resolveTraceId(HttpServletRequest request) {
        if (request == null) {
            return UUID.randomUUID().toString();
        }
        Object attr = request.getAttribute(ApiSecurityConstants.REQUEST_ID_ATTRIBUTE);
        return attr instanceof String s && !s.isBlank() ? s : UUID.randomUUID().toString();
    }
}
