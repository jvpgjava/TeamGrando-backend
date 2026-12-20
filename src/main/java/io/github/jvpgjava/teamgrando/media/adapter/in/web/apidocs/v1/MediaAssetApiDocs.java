package io.github.jvpgjava.teamgrando.media.adapter.in.web.apidocs.v1;

import io.github.jvpgjava.teamgrando.common.security.ApiSecurityConstants;
import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.media.adapter.in.web.dto.v1.AssetMetadataResponse;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

@Tag(
        name = "Media Assets",
        description =
                "Upload privado em quarentena, validação magic bytes, EXIF strip, ACL e stream"
                        + " Range.")
@SecurityRequirement(name = ApiSecurityConstants.BEARER_AUTH_SCHEME)
public interface MediaAssetApiDocs {

    @Operation(summary = "Enviar ativo de mídia privado (multipart, Idempotency-Key obrigatório)")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ativo recebido e processado"),
        @ApiResponse(responseCode = "200", description = "Replay idempotente retornado"),
        @ApiResponse(responseCode = "409", description = "Conflito de idempotência"),
        @ApiResponse(
                responseCode = "413",
                description = "Arquivo acima do limite ou cota excedida"),
        @ApiResponse(responseCode = "415", description = "MIME falso ou formato proibido")
    })
    ResponseEntity<AssetMetadataResponse> upload(
            UUID idempotencyKey,
            AssetKind kind,
            AssetVisibility visibility,
            MultipartFile file,
            AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest);

    @Operation(summary = "Consultar metadados do ativo autorizado por ACL")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Metadados retornados"),
        @ApiResponse(responseCode = "404", description = "Ativo inexistente ou sem ACL")
    })
    ResponseEntity<AssetMetadataResponse> getMetadata(
            UUID assetId, AuthenticatedPrincipal principal);

    @Operation(summary = "Baixar ou fazer streaming Range (206) de ativo READY autorizado por ACL")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conteúdo completo"),
        @ApiResponse(responseCode = "206", description = "Conteúdo parcial (Range)"),
        @ApiResponse(
                responseCode = "404",
                description = "Ativo em quarentena, rejeitado, excluído ou sem ACL"),
        @ApiResponse(responseCode = "416", description = "Range fora dos limites")
    })
    ResponseEntity<InputStreamResource> download(
            UUID assetId, String rangeHeader, AuthenticatedPrincipal principal);

    @Operation(summary = "Excluir ativo com marcação de retenção auditada")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Ativo excluído"),
        @ApiResponse(responseCode = "404", description = "Ativo inexistente ou sem permissão")
    })
    ResponseEntity<Void> delete(
            UUID assetId, AuthenticatedPrincipal principal, HttpServletRequest httpRequest);
}
