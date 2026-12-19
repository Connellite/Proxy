package io.github.connellite.proxy.proxy.outbound.tls;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public final class ClientHelloFixture {

    private ClientHelloFixture() {
    }

    /** Minimal TLS 1.2 record carrying a ClientHello, with an SNI extension when {@code host} is set. */
    public static byte[] clientHelloRecord(String host) {
        ByteArrayOutputStream extensions = new ByteArrayOutputStream();
        // supported_groups before SNI, so the name is not at a fixed offset
        writeShort(extensions, 10);
        writeShort(extensions, 4);
        writeShort(extensions, 2);
        writeShort(extensions, 29);
        if (host != null) {
            byte[] name = host.getBytes(StandardCharsets.US_ASCII);
            writeShort(extensions, 0);
            writeShort(extensions, name.length + 5);
            writeShort(extensions, name.length + 3);
            extensions.write(0);
            writeShort(extensions, name.length);
            extensions.writeBytes(name);
        }
        // extended_master_secret after SNI, as in real ClientHellos
        writeShort(extensions, 23);
        writeShort(extensions, 0);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeShort(body, 0x0303);
        body.writeBytes(new byte[32]);
        body.write(0);
        writeShort(body, 2);
        writeShort(body, 0x1301);
        body.write(1);
        body.write(0);
        writeShort(body, extensions.size());
        body.writeBytes(extensions.toByteArray());

        ByteArrayOutputStream handshake = new ByteArrayOutputStream();
        handshake.write(1);
        handshake.write(0);
        writeShort(handshake, body.size());
        handshake.writeBytes(body.toByteArray());

        ByteArrayOutputStream record = new ByteArrayOutputStream();
        record.write(22);
        writeShort(record, 0x0301);
        writeShort(record, handshake.size());
        record.writeBytes(handshake.toByteArray());
        return record.toByteArray();
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value >> 8);
        out.write(value);
    }
}
