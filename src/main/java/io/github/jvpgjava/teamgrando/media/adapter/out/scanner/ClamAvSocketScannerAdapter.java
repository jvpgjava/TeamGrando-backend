package io.github.jvpgjava.teamgrando.media.adapter.out.scanner;

import io.github.jvpgjava.teamgrando.media.application.port.out.MalwareScannerPort;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class ClamAvSocketScannerAdapter implements MalwareScannerPort {

    private static final int CHUNK_SIZE = 8192;

    private final String host;
    private final int port;
    private final int timeoutMs;

    public ClamAvSocketScannerAdapter(String host, int port, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public ScanResult scan(byte[] content, String mimeType) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            OutputStream out = socket.getOutputStream();
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            int offset = 0;
            while (offset < content.length) {
                int len = Math.min(CHUNK_SIZE, content.length - offset);
                out.write(ByteBuffer.allocate(4).putInt(len).array());
                out.write(content, offset, len);
                offset += len;
            }
            out.write(new byte[] {0, 0, 0, 0});
            out.flush();

            String response = readNullTerminated(socket.getInputStream());
            if (response.endsWith("OK")) {
                return ScanResult.clean();
            }
            if (response.contains("FOUND")) {
                return ScanResult.infected("CLAMAV_MALWARE_DETECTED");
            }
            return ScanResult.error("CLAMAV_UNEXPECTED_RESPONSE");
        } catch (IOException ex) {
            return ScanResult.error("CLAMAV_UNAVAILABLE");
        }
    }

    private static String readNullTerminated(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != 0) {
            baos.write(b);
        }
        return baos.toString(StandardCharsets.UTF_8).trim();
    }
}
