package io.github.connellite.proxy.tunnel.connection;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.TunnelPeer;
import io.github.connellite.proxy.service.TunnelDialAllowCatalog;
import io.github.connellite.proxy.service.TunnelForwardCatalog;
import io.github.connellite.proxy.service.TunnelIdentityService;
import io.github.connellite.proxy.service.TunnelPeerService;
import io.github.connellite.proxy.util.HostPort;
import io.netty.handler.ssl.SslContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class TunnelClientRuntime {

    private final TunnelPeerService peerService;
    private final TunnelIdentityService identityService;
    private final TunnelForwardCatalog forwardCatalog;
    private final TunnelDialAllowCatalog dialAllowCatalog;
    private final Object lock = new Object();
    private TunnelLink link;

    public void restart(AppSettings settings) {
        synchronized (lock) {
            stop();
            if (settings == null || !settings.isTunnelClientEnabled()) {
                log.info("SSH bridge client disabled");
                return;
            }
            settings = identityService.ensureStation(settings);
            if (StringUtils.isBlank(settings.getTunnelClientFingerprint())) {
                throw new IllegalArgumentException("Relay fingerprint is required");
            }
            HostPort server = HostPort.parse(settings.getTunnelClientServer(), 7000);
            try {
                SslContext ssl = TunnelLink.clientSsl(settings.getTunnelClientFingerprint());
                forwardCatalog.reload();
                dialAllowCatalog.reload();
                TunnelLink next = new TunnelLink(ssl, settings.getTunnelClientToken(), settings.getTunnelStationUuid(),
                        forwardCatalog.forwards(), dialAllowCatalog.networks(), settings.getTunnelStationPassword());
                next.setClipboardEnabled(settings.isTunnelClipboardEnabled());
                applyPeers(next);
                next.start(server.host(), server.port());
                link = next;
                log.info("SSH bridge client dialing {}:{}", server.host(), server.port());
            } catch (RuntimeException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalStateException(ex.getMessage() == null ? "Tunnel client did not start" : ex.getMessage(), ex);
            }
        }
    }

    public void stop() {
        TunnelLink current = link;
        link = null;
        if (current != null) {
            current.close();
        }
    }

    public void refreshForwards() {
        synchronized (lock) {
            forwardCatalog.reload();
            TunnelLink current = link;
            if (current != null) {
                current.setForwards(forwardCatalog.forwards());
            }
        }
    }

    public void refreshDialAllow() {
        synchronized (lock) {
            dialAllowCatalog.reload();
            TunnelLink current = link;
            if (current != null) {
                current.setDialAllow(dialAllowCatalog.networks());
            }
        }
    }

    public void reloadPeers() {
        TunnelLink current = link;
        if (current != null) {
            applyPeers(current);
        }
    }

    public void updatePassword(String password) {
        synchronized (lock) {
            TunnelLink current = link;
            if (current != null) {
                log.info("SSH bridge station password updated");
                current.setStationPassword(password);
            }
        }
    }

    public void connect(String uuid) {
        TunnelLink current = link;
        if (current == null || !current.running()) {
            throw new IllegalStateException("This station is not connected to the relay");
        }
        log.info("SSH bridge connect requested for {}", uuid);
        current.requestConnect(uuid, passwordOf(uuid));
    }

    public void disconnect() {
        TunnelLink current = link;
        if (current != null) {
            log.info("SSH bridge disconnect requested");
            current.requestDisconnect();
        }
    }

    public Status status() {
        TunnelLink current = link;
        if (current == null) {
            return new Status(false, 0, "", "", false, 0, false, "");
        }
        return new Status(current.helloOk(), current.role(), current.activePeer(), current.incomingPeer(),
                current.listening(), current.localPort(), current.helloFailed(), current.deniedPeer());
    }

    private void applyPeers(TunnelLink current) {
        List<TunnelPeer> peers = peerService.list();
        List<String> watch = new ArrayList<>();
        Map<String, String> passwords = new HashMap<>();
        String auto = "";
        for (TunnelPeer peer : peers) {
            watch.add(peer.getPeerUuid());
            passwords.put(peer.getPeerUuid(), peer.getPassword() == null ? "" : peer.getPassword());
            if (peer.isAutoConnect()) {
                auto = peer.getPeerUuid();
            }
        }
        current.setPeerPasswords(passwords);
        current.watch(watch);
        current.setAutoPeer(auto);
        if (!auto.isEmpty() && !auto.equals(current.activePeer())) {
            current.requestConnect(auto);
        }
    }

    private String passwordOf(String uuid) {
        for (TunnelPeer peer : peerService.list()) {
            if (uuid.equals(peer.getPeerUuid())) {
                return peer.getPassword() == null ? "" : peer.getPassword();
            }
        }
        return "";
    }

    public record Status(boolean connected, int role, String activePeer, String incomingPeer, boolean listening,
                         int localPort, boolean refused, String deniedPeer) {
            public Status(boolean connected, int role, String activePeer, String incomingPeer, boolean listening,
                          int localPort, boolean refused, String deniedPeer) {
                this.connected = connected;
                this.role = role;
                this.activePeer = activePeer == null ? "" : activePeer;
                this.incomingPeer = incomingPeer == null ? "" : incomingPeer;
                this.listening = listening;
                this.localPort = localPort;
                this.refused = refused;
                this.deniedPeer = deniedPeer == null ? "" : deniedPeer;
            }
        }
}
