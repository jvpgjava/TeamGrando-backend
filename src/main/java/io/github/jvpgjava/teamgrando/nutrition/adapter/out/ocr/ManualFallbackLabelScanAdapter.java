package io.github.jvpgjava.teamgrando.nutrition.adapter.out.ocr;

import io.github.jvpgjava.teamgrando.nutrition.application.port.out.LabelScanPort;
import java.util.UUID;

public final class ManualFallbackLabelScanAdapter implements LabelScanPort {

    @Override
    public ScanOutcome analyzeLabel(UUID assetId, String mimeType) {
        return ScanOutcome.manualRequired("manual-fallback");
    }
}
