package io.github.connellite.proxy.proxy.outbound;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.StandardProtocolFamily;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.util.concurrent.ThreadLocalRandom;

/**
 * One UDP DNS question sent on the selected interface, unless the server itself is loopback.
 */
final class PinnedDnsQuery {

    private PinnedDnsQuery() {
    }

    static InetAddress lookup(String host, int type, InetAddress server, int timeoutMs, OutboundRoute.Selected nic)
            throws IOException {
        if (nic == null) {
            throw new IOException("Outbound interface is not available");
        }
        int id = ThreadLocalRandom.current().nextInt(1, 0xffff);
        byte[] wire = PinnedDnsMessages.query(host, type, id);
        StandardProtocolFamily family = server instanceof Inet6Address
                ? StandardProtocolFamily.INET6
                : StandardProtocolFamily.INET;
        try (DatagramChannel channel = DatagramChannel.open(family)) {
            channel.configureBlocking(true);
            InetSocketAddress destination = new InetSocketAddress(server, 53);
            if (!server.isLoopbackAddress()) {
                OutboundRoute.pin(channel, destination);
            }
            channel.send(ByteBuffer.wrap(wire), destination);
            channel.socket().setSoTimeout(timeoutMs);
            ByteBuffer response = ByteBuffer.allocate(4096);
            if (channel.receive(response) == null) {
                throw new SocketTimeoutException("DNS query to " + server.getHostAddress() + " timed out");
            }
            response.flip();
            byte[] body = new byte[response.remaining()];
            response.get(body);
            return PinnedDnsMessages.answer(body, type, id);
        }
    }
}
