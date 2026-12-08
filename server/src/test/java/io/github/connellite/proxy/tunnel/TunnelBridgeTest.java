package io.github.connellite.proxy.tunnel;

import io.github.connellite.proxy.tunnel.connection.TunnelEnds;
import io.github.connellite.proxy.tunnel.connection.TunnelLink;
import io.github.connellite.proxy.tunnel.relay.TunnelRelayHub;
import io.github.connellite.proxy.tunnel.relay.TunnelStationStore;
import io.github.connellite.proxy.util.AllowNetworks;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class TunnelBridgeTest {

    private static final String TOKEN = "relay-token";
    private static final String AGENT = UUID.randomUUID().toString();
    private static final String VISITOR = UUID.randomUUID().toString();
    private static final String OTHER = UUID.randomUUID().toString();

    private SelfSignedCertificate certificate;
    private SslContext serverSsl;
    private SslContext clientSsl;
    private TunnelRelayHub hub;
    private final List<TunnelLink> links = new CopyOnWriteArrayList<>();
    private ServerSocket sshd;
    private final List<Byte> inbound = new CopyOnWriteArrayList<>();
    private final AtomicInteger eofs = new AtomicInteger();

    @BeforeEach
    void setUp() throws Exception {
        certificate = new SelfSignedCertificate();
        X509Certificate leaf = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.FileInputStream(certificate.certificate()));
        serverSsl = SslContextBuilder.forServer(certificate.certificate(), certificate.privateKey()).build();
        clientSsl = TunnelLink.clientSsl(TunnelFingerprint.of(leaf));
    }

    @AfterEach
    void tearDown() throws Exception {
        for (TunnelLink link : links) {
            link.close();
        }
        if (hub != null) {
            hub.stop();
        }
        if (sshd != null) {
            sshd.close();
        }
        if (certificate != null) {
            certificate.delete();
        }
    }

    @Test
    void bytesPassBothWays() throws Exception {
        startHub(AllowNetworks.everyone());
        TunnelLink agent = link(AGENT);
        TunnelLink visitor = link(VISITOR);
        agent.start("127.0.0.1", hub.port());
        visitor.start("127.0.0.1", hub.port());
        await(() -> agent.helloOk() && visitor.helloOk());
        visitor.watch(List.of(AGENT));
        visitor.requestConnect(AGENT);
        await(visitor::listening);
        assertEcho(visitor.localPort(), "ping", "pong");
    }

    @Test
    void wrongTokenDoesNotStoreTheStation() throws Exception {
        Seen seen = new Seen();
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), AllowNetworks.everyone(), seen);
        hub.start("127.0.0.1", 0);
        TunnelLink visitor = new TunnelLink(clientSsl, "nope", VISITOR, TunnelEnds.production());
        links.add(visitor);
        visitor.start("127.0.0.1", hub.port());
        await(visitor::helloFailed);
        assertThat(seen.uuids).isEmpty();
    }

    @Test
    void networkFilterDropsTheConnectionBeforeHello() throws Exception {
        Seen blocked = new Seen();
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), AllowNetworks.parseAll(List.of("10.0.0.0/8")), blocked);
        hub.start("127.0.0.1", 0);
        TunnelLink visitor = link(VISITOR);
        visitor.start("127.0.0.1", hub.port());
        Thread.sleep(400);
        assertThat(visitor.helloOk()).isFalse();
        assertThat(blocked.uuids).isEmpty();
        hub.stop();

        Seen allowed = new Seen();
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), AllowNetworks.parseAll(List.of("127.0.0.1/32")), allowed);
        hub.start("127.0.0.1", 0);
        TunnelLink second = link(VISITOR);
        second.start("127.0.0.1", hub.port());
        await(second::helloOk);
        assertThat(allowed.uuids).contains(VISITOR);

        Seen open = new Seen();
        hub.stop();
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), AllowNetworks.everyone(), open);
        hub.start("127.0.0.1", 0);
        TunnelLink third = link(AGENT);
        third.start("127.0.0.1", hub.port());
        await(third::helloOk);
        assertThat(open.uuids).contains(AGENT);
    }

    @Test
    void removingOneTokenLeavesTheOtherStationConnected() throws Exception {
        String otherToken = "second-token";
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN, otherToken), AllowNetworks.everyone(), new Seen());
        hub.start("127.0.0.1", 0);
        TunnelLink first = link(AGENT);
        TunnelLink second = new TunnelLink(clientSsl, otherToken, VISITOR, TunnelEnds.production());
        links.add(second);
        first.start("127.0.0.1", hub.port());
        second.start("127.0.0.1", hub.port());
        await(() -> first.helloOk() && second.helloOk());
        hub.removeToken(TOKEN);
        await(() -> !first.helloOk() && second.helloOk());
        assertThat(hub.online()).contains(VISITOR);
        assertThat(hub.online()).doesNotContain(AGENT);
    }

    @Test
    void connectToAnOfflineStationDoesNotListen() throws Exception {
        startHub(AllowNetworks.everyone());
        TunnelLink visitor = link(VISITOR);
        visitor.start("127.0.0.1", hub.port());
        await(visitor::helloOk);
        visitor.watch(List.of(AGENT));
        visitor.requestConnect(AGENT);
        Thread.sleep(300);
        assertThat(visitor.listening()).isFalse();
    }

    @Test
    void autoConnectsWhenTheOtherStationComesOnlineAndAgainAfterReconnect() throws Exception {
        startHub(AllowNetworks.everyone());
        TunnelLink visitor = link(VISITOR);
        visitor.watch(List.of(AGENT));
        visitor.setAutoPeer(AGENT);
        visitor.start("127.0.0.1", hub.port());
        await(visitor::helloOk);
        Thread.sleep(200);
        assertThat(visitor.listening()).isFalse();

        TunnelLink agent = link(AGENT);
        agent.start("127.0.0.1", hub.port());
        await(visitor::listening);
        assertEcho(visitor.localPort(), "one", "ONE");

        agent.close();
        links.remove(agent);
        await(() -> !visitor.listening());

        TunnelLink again = link(AGENT);
        again.start("127.0.0.1", hub.port());
        await(visitor::listening);
        assertEcho(visitor.localPort(), "two", "TWO");
    }

    @Test
    void aSecondHelloReplacesTheFirstAndASecondConnectDropsThePreviousBridge() throws Exception {
        startHub(AllowNetworks.everyone());
        TunnelLink first = link(AGENT);
        first.start("127.0.0.1", hub.port());
        await(first::helloOk);
        TunnelLink second = link(AGENT);
        second.start("127.0.0.1", hub.port());
        await(() -> second.helloOk() && !first.helloOk());
        first.close();
        links.remove(first);
        Thread.sleep(200);
        assertThat(second.helloOk()).isTrue();
        assertThat(hub.online()).contains(AGENT);

        TunnelLink other = link(OTHER);
        other.start("127.0.0.1", hub.port());
        TunnelLink visitor = link(VISITOR);
        visitor.start("127.0.0.1", hub.port());
        await(() -> other.helloOk() && visitor.helloOk() && second.helloOk());
        visitor.watch(List.of(AGENT, OTHER));
        visitor.requestConnect(AGENT);
        await(visitor::listening);
        Socket held = new Socket("127.0.0.1", visitor.localPort());
        held.setSoTimeout(5000);
        held.getOutputStream().write('A');
        held.getOutputStream().flush();
        await(() -> inbound.contains((byte) 'A'));
        int closed = eofs.get();
        visitor.requestConnect(OTHER);
        await(() -> OTHER.equals(visitor.activePeer()) && visitor.listening() && eofs.get() > closed);
        writeByte(visitor.localPort(), (byte) 'B');
        await(() -> inbound.contains((byte) 'B'));
        held.close();
    }

    private void startHub(AllowNetworks allows) throws Exception {
        sshd = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread accepter = new Thread(this::acceptSshd, "tunnel-sshd");
        accepter.setDaemon(true);
        accepter.start();
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), allows, new Seen());
        hub.start("127.0.0.1", 0);
    }

    private void acceptSshd() {
        try {
            while (!sshd.isClosed()) {
                Socket socket = sshd.accept();
                Thread copy = new Thread(() -> echo(socket), "tunnel-echo");
                copy.setDaemon(true);
                copy.start();
            }
        } catch (Exception ignored) {
            // The socket is closed when the test ends.
        }
    }

    private void echo(Socket socket) {
        try {
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            int value = in.read();
            if (value < 0) {
                eofs.incrementAndGet();
                return;
            }
            inbound.add((byte) value);
            if (value == 'p') {
                out.write(new byte[] {'p', 'o', 'n', 'g'});
            } else if (value == 'o') {
                out.write(new byte[] {'O', 'N', 'E'});
            } else if (value == 't') {
                out.write(new byte[] {'T', 'W', 'O'});
            } else {
                out.write(value);
            }
            out.flush();
            while (in.read() >= 0) {
                // Drain until the bridge closes this sshd socket.
            }
            eofs.incrementAndGet();
        } catch (Exception ignored) {
            eofs.incrementAndGet();
        }
    }

    private TunnelLink link(String uuid) {
        int dial = sshd == null ? 22 : sshd.getLocalPort();
        TunnelLink link = new TunnelLink(clientSsl, TOKEN, uuid, new TunnelEnds("127.0.0.1", 0, "127.0.0.1", dial));
        links.add(link);
        return link;
    }

    private void assertEcho(int port, String outbound, String inbound) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write(outbound.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            out.flush();
            byte[] got = socket.getInputStream().readNBytes(inbound.length());
            assertThat(new String(got, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo(inbound);
        }
    }

    private void writeByte(int port, byte value) throws Exception {
        await(() -> port > 0 && canConnect(port));
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(value);
            socket.getOutputStream().flush();
            Thread.sleep(100);
        }
    }

    private static boolean canConnect(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new java.net.InetSocketAddress("127.0.0.1", port), 200);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static void await(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < end) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("timed out");
    }

    private static final class Seen implements TunnelStationStore {
        private final List<String> uuids = new CopyOnWriteArrayList<>();

        @Override
        public void remember(String uuid) {
            uuids.add(uuid);
        }
    }
}
