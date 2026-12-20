package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

public record ReversalResponse(
        LedgerEntryResponse reversalEntry,
        int previousLevel,
        int currentLevel,
        long availableBalance,
        long debtBalance) {}
