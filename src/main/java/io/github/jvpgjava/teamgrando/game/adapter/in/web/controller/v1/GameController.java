package io.github.jvpgjava.teamgrando.game.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.apidocs.v1.GameApiDocs;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.GameLevelsResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.LedgerPageResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1.WalletResponse;
import io.github.jvpgjava.teamgrando.game.adapter.in.web.mapper.v1.GameHttpMapper;
import io.github.jvpgjava.teamgrando.game.application.port.in.GameEconomyUseCase;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class GameController implements GameApiDocs {

    private final GameEconomyUseCase gameEconomyUseCase;
    private final GameHttpMapper mapper;

    public GameController(GameEconomyUseCase gameEconomyUseCase, GameHttpMapper mapper) {
        this.gameEconomyUseCase = gameEconomyUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/me/wallet")
    public ResponseEntity<WalletResponse> getMyWallet(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toWalletResponse(gameEconomyUseCase.getMyWallet(principal.accountId())));
    }

    @Override
    @GetMapping("/me/ledger")
    public ResponseEntity<LedgerPageResponse> getMyLedger(
            @RequestParam(required = false) GameAssetType assetType,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        GameEconomyUseCase.LedgerPageResult page =
                gameEconomyUseCase.getMyLedger(
                        new GameEconomyUseCase.ListLedgerQuery(
                                principal.accountId(),
                                assetType,
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(mapper.toLedgerPageResponse(page));
    }

    @Override
    @GetMapping("/game/levels")
    public ResponseEntity<GameLevelsResponse> getLevels(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(mapper.toLevelsResponse(gameEconomyUseCase.getLevelsCatalog()));
    }
}
