package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.tunnel.TunnelFingerprint;
import io.github.connellite.proxy.tunnel.TunnelFrames;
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

import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

class ClipboardBridgeTest {

    private static final String TOKEN = "relay-token";
    private static final String PASSWORD = "secret";
    private static final String AGENT = UUID.randomUUID().toString();
    private static final String VISITOR = UUID.randomUUID().toString();

    private SelfSignedCertificate certificate;
    private SslContext serverSsl;
    private SslContext clientSsl;
    private TunnelRelayHub hub;
    private final List<TunnelLink> links = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        certificate = new SelfSignedCertificate();
        X509Certificate leaf;
        try (var input = new FileInputStream(certificate.certificate())) {
            leaf = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
        serverSsl = SslContextBuilder.forServer(certificate.certificate(), certificate.privateKey()).build();
        clientSsl = TunnelLink.clientSsl(TunnelFingerprint.of(leaf));
        hub = new TunnelRelayHub(serverSsl, List.of(TOKEN), AllowNetworks.everyone(), TunnelStationStore.NONE);
        hub.start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        for (TunnelLink link : links) {
            link.close();
        }
        if (hub != null) {
            hub.stop();
        }
        if (certificate != null) {
            certificate.delete();
        }
    }

    @Test
    void textIsCopiedInline() throws Exception {
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        visitorClip.put(ClipboardFormats.TEXT, "bridge-clipboard".getBytes(StandardCharsets.UTF_8));
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, true);
        bridge(visitor, agent);
        await(() -> "bridge-clipboard".equals(text(agentClip)));
        assertThat(visitor.helloOk()).isTrue();
        assertThat(agent.helloOk()).isTrue();
    }

    @Test
    void pngIsCopiedInline() throws Exception {
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 1, 2, 3, 4};
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        visitorClip.put(ClipboardFormats.PNG, png);
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, true);
        bridge(visitor, agent);
        await(() -> Arrays.equals(png, agentClip.get(ClipboardFormats.PNG)));
        assertThat(visitor.helloOk()).isTrue();
    }

    @Test
    void largePayloadUsesTheStreamWhenTheVisitorOwnsIt() throws Exception {
        // The payload would fit if the length prefix and frame type were omitted.
        byte[] body = payload(TunnelFrames.MAX_BODY - 17);
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        visitorClip.put(ClipboardFormats.TEXT, body);
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, true);
        bridge(visitor, agent);
        await(() -> Arrays.equals(body, agentClip.get(ClipboardFormats.TEXT)), 15);
        assertThat(visitor.helloOk()).isTrue();
        assertThat(agent.helloOk()).isTrue();
    }

    @Test
    void largePayloadUsesTheStreamWhenTheAgentOwnsIt() throws Exception {
        byte[] body = payload(TunnelFrames.MAX_BODY);
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        agentClip.put(ClipboardFormats.TEXT, body);
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, true);
        bridge(visitor, agent);
        await(() -> Arrays.equals(body, visitorClip.get(ClipboardFormats.TEXT)), 15);
        assertThat(visitor.helloOk()).isTrue();
        assertThat(agent.helloOk()).isTrue();
    }

    @Test
    void oversizedPayloadIsRejectedWithoutAStream() throws Exception {
        byte[] body = payload(ClipboardFormats.HARD_MAX + 1);
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        visitorClip.put(ClipboardFormats.TEXT, body);
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, true);
        bridge(visitor, agent);
        await(() -> visitorClip.snapshots() >= 3);
        assertThat(visitor.clipboardOffered()).isFalse();
        assertThat(agentClip.get(ClipboardFormats.TEXT)).isNull();
        visitorClip.put(ClipboardFormats.TEXT, "small".getBytes(StandardCharsets.UTF_8));
        await(() -> "small".equals(text(agentClip)));
        assertThat(visitor.helloOk()).isTrue();
        assertThat(agent.helloOk()).isTrue();
    }

    @Test
    void disabledPeerDoesNotApply() throws Exception {
        FakeClipboardAccess visitorClip = new FakeClipboardAccess();
        FakeClipboardAccess agentClip = new FakeClipboardAccess();
        visitorClip.put(ClipboardFormats.TEXT, "secret".getBytes(StandardCharsets.UTF_8));
        TunnelLink visitor = station(VISITOR, visitorClip, true);
        TunnelLink agent = station(AGENT, agentClip, false);
        bridge(visitor, agent);
        await(visitor::clipboardOffered);
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(600);
        await(() -> System.nanoTime() > end);
        assertThat(agentClip.get(ClipboardFormats.TEXT)).isNull();
        assertThat(visitor.helloOk()).isTrue();
        assertThat(agent.helloOk()).isTrue();
    }

    @Test
    void unknownControlFrameClosesTheChannel() throws Exception {
        TunnelLink visitor = station(VISITOR, new FakeClipboardAccess(), false);
        visitor.start("127.0.0.1", hub.port());
        await(visitor::helloOk);
        visitor.writeControl(99, new byte[0]);
        await(() -> !visitor.helloOk());
    }

    private TunnelLink station(String uuid, FakeClipboardAccess clipboard, boolean enabled) {
        TunnelLink link = new TunnelLink(clientSsl, TOKEN, uuid, List.of(), AllowNetworks.nobody(), PASSWORD);
        link.setClipboardAccess(clipboard);
        link.setClipboardEnabled(enabled);
        links.add(link);
        return link;
    }

    private void bridge(TunnelLink visitor, TunnelLink agent) throws Exception {
        agent.start("127.0.0.1", hub.port());
        visitor.start("127.0.0.1", hub.port());
        await(() -> agent.helloOk() && visitor.helloOk());
        visitor.watch(List.of(AGENT));
        visitor.requestConnect(AGENT, PASSWORD);
        await(() -> visitor.role() == TunnelFrames.ROLE_VISITOR && agent.role() == TunnelFrames.ROLE_AGENT);
    }

    private static String text(FakeClipboardAccess clipboard) {
        byte[] body = clipboard.get(ClipboardFormats.TEXT);
        return body == null ? null : new String(body, StandardCharsets.UTF_8);
    }

    private static byte[] payload(int size) {
        byte[] body = new byte[size];
        for (int i = 0; i < body.length; i++) {
            body[i] = (byte) (i * 31 + 7);
        }
        return body;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        await(condition, 8);
    }

    private static void await(BooleanSupplier condition, int seconds) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < end) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("timed out");
    }
}
