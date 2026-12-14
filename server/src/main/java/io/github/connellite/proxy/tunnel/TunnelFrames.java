package io.github.connellite.proxy.tunnel;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Length-prefixed frames on the relay TLS connection. After {@link #STREAM_READY} the socket carries raw bytes.
 */
@UtilityClass
public final class TunnelFrames {

    public static final int MAX_BODY = 1024 * 1024;
    public static final int MAX_WATCH = 64;

    public static final int HELLO = 1;
    public static final int HELLO_OK = 2;
    public static final int HELLO_FAIL = 3;
    public static final int PING = 4;
    public static final int PONG = 5;
    public static final int WATCH = 6;
    public static final int PEER = 7;
    public static final int CONNECT = 8;
    public static final int CONNECT_OK = 9;
    public static final int CONNECT_OFFLINE = 10;
    public static final int DISCONNECT = 11;
    public static final int OPEN_STREAM = 12;
    public static final int STREAM_HELLO = 13;
    public static final int STREAM_READY = 14;
    public static final int STATION_PASSWORD = 15;
    public static final int CONNECT_DENIED = 16;

    public static final int ROLE_VISITOR = 1;
    public static final int ROLE_AGENT = 2;

    public static ByteBuf encode(ByteBuf buffer, int type, byte[] body) {
        byte[] payload = body == null ? new byte[0] : body;
        buffer.writeInt(1 + payload.length);
        buffer.writeByte(type);
        buffer.writeBytes(payload);
        return buffer;
    }

    public static byte[] hello(String token, String uuid, String password) {
        ByteBuf buf = Unpooled.buffer();
        try {
            putString(buf, token);
            putString(buf, uuid);
            putString(buf, password == null ? "" : password);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static byte[] connect(String uuid, String password) {
        ByteBuf buf = Unpooled.buffer();
        try {
            putString(buf, uuid);
            putString(buf, password == null ? "" : password);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static byte[] oneUuid(String uuid) {
        ByteBuf buf = Unpooled.buffer();
        try {
            putString(buf, uuid);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static byte[] watch(List<String> uuids) {
        ByteBuf buf = Unpooled.buffer();
        try {
            int count = Math.min(uuids.size(), MAX_WATCH);
            buf.writeShort(count);
            for (int i = 0; i < count; i++) {
                putString(buf, uuids.get(i));
            }
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static byte[] peer(String uuid, boolean online) {
        ByteBuf buf = Unpooled.buffer();
        try {
            putString(buf, uuid);
            buf.writeByte(online ? 1 : 0);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static byte[] connectOk(int role, String uuid) {
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeByte(role);
            putString(buf, uuid);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    /** {@code OPEN_STREAM}: stream id, listener socket mark, target host, target port. */
    public static byte[] openStream(long id, long mark, String host, int port) {
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeLong(id);
            buf.writeLong(mark);
            putString(buf, host == null ? "" : host);
            buf.writeShort(port);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static OpenStream readOpenStream(ByteBuf buf) {
        long id = buf.readLong();
        long mark = buf.readLong();
        String host = readString(buf);
        int port = buf.readUnsignedShort();
        return new OpenStream(id, mark, host, port);
    }

    public record OpenStream(long id, long mark, String host, int port) {
    }

    public static byte[] streamHello(String token, String uuid, long id) {
        ByteBuf buf = Unpooled.buffer();
        try {
            putString(buf, token);
            putString(buf, uuid);
            buf.writeLong(id);
            return copy(buf);
        } finally {
            buf.release();
        }
    }

    public static void putString(ByteBuf buf, String value) {
        byte[] bytes = value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 65535) {
            throw new IllegalArgumentException("frame string is too long");
        }
        buf.writeShort(bytes.length);
        buf.writeBytes(bytes);
    }

    public static String readString(ByteBuf buf) {
        int length = buf.readUnsignedShort();
        if (buf.readableBytes() < length) {
            throw new IllegalArgumentException("truncated frame string");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static List<String> readWatch(ByteBuf buf) {
        int count = buf.readUnsignedShort();
        if (count > MAX_WATCH) {
            throw new IllegalArgumentException("too many watched stations");
        }
        List<String> uuids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            uuids.add(readString(buf));
        }
        return uuids;
    }

    public static boolean tokenEquals(String expected, String actual) {
        byte[] left = expected == null ? new byte[0] : expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = actual == null ? new byte[0] : actual.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }

    public static boolean isUuid(String value) {
        if (value == null || value.length() != 36) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static byte[] copy(ByteBuf buf) {
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }
}
