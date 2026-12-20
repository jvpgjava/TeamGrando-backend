package io.github.jvpgjava.teamgrando.media.adapter.out.scanner;

import io.github.jvpgjava.teamgrando.media.application.port.out.MalwareScannerPort;
import java.nio.charset.StandardCharsets;

public class BasicSignatureScannerAdapter implements MalwareScannerPort {

    // Standard EICAR antivirus test pattern (harmless string recognized by AV engines).
    private static final byte[] EICAR_SIGNATURE =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*"
                    .getBytes(StandardCharsets.US_ASCII);

    @Override
    public ScanResult scan(byte[] content, String mimeType) {
        if (containsSubsequence(content, EICAR_SIGNATURE)) {
            return ScanResult.infected("EICAR_TEST_SIGNATURE");
        }
        return ScanResult.clean();
    }

    private static boolean containsSubsequence(byte[] haystack, byte[] needle) {
        if (haystack == null || needle.length == 0 || haystack.length < needle.length) {
            return false;
        }
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
