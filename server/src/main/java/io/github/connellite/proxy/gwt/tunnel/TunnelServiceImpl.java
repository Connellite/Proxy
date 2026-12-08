package io.github.connellite.proxy.gwt.tunnel;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPeerRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelStationRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelTokenRowGWTDTO;
import io.github.connellite.proxy.client.rpc.tunnel.TunnelService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.model.TunnelPeer;
import io.github.connellite.proxy.model.TunnelRelayAllow;
import io.github.connellite.proxy.model.TunnelStation;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.TunnelAllowService;
import io.github.connellite.proxy.service.TunnelIdentityService;
import io.github.connellite.proxy.model.TunnelRelayToken;
import io.github.connellite.proxy.service.TunnelPeerService;
import io.github.connellite.proxy.service.TunnelRelayTokenService;
import io.github.connellite.proxy.service.TunnelStationService;
import io.github.connellite.proxy.tls.TlsService;
import io.github.connellite.proxy.tunnel.TunnelFrames;
import io.github.connellite.proxy.tunnel.connection.TunnelClientRuntime;
import io.github.connellite.proxy.tunnel.relay.TunnelRelayRuntime;
import io.github.connellite.proxy.util.HostPort;
import io.github.connellite.proxy.util.LocalBindAddresses;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class TunnelServiceImpl extends GwtRemoteServiceServlet implements TunnelService {

    private final SettingsService settingsService;
    private final TunnelIdentityService identityService;
    private final TunnelAllowService allowService;
    private final TunnelRelayTokenService tokenService;
    private final TunnelStationService stationService;
    private final TunnelPeerService peerService;
    private final TunnelRelayRuntime relayRuntime;
    private final TunnelClientRuntime clientRuntime;
    private final TlsService tlsService;
    private final AdminRpcSupport rpc;

    @Override
    public TunnelPageGWTDTO getTunnelPage() {
        AppSettings settings = identityService.ensureStation(settingsService.get());
        return page(settings);
    }

    @Override
    public void saveRelay(boolean enabled, String bindHost, int port) throws AdminRpcException {
        try {
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535");
            }
            String host = StringUtils.trimToEmpty(bindHost);
            if (host.isEmpty()) {
                throw new IllegalArgumentException("Bind address is required");
            }
            AppSettings settings = identityService.ensureStation(settingsService.get());
            settings.setTunnelRelayEnabled(enabled);
            settings.setTunnelRelayBindHost(host);
            settings.setTunnelRelayPort(port);
            settingsService.save(settings);
            relayRuntime.restart(settings);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save the relay", ex);
        }
    }

    @Override
    public void addToken(String description) throws AdminRpcException {
        try {
            tokenService.add(description);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to add the relay token", ex);
        }
    }

    @Override
    public void deleteToken(long id) throws AdminRpcException {
        try {
            tokenService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the relay token", ex);
        }
    }

    @Override
    public void saveAllow(String cidr) throws AdminRpcException {
        try {
            allowService.save(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save the network", ex);
        }
    }

    @Override
    public void deleteAllow(long id) throws AdminRpcException {
        try {
            allowService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the network", ex);
        }
    }

    @Override
    public void saveClient(boolean enabled, String server, String token, String fingerprint,
                           String listenHost, int listenPort, String sshdHost, int sshdPort) throws AdminRpcException {
        try {
            if (enabled) {
                HostPort.parse(server, 7000);
            }
            if (listenPort < 1 || listenPort > 65535 || sshdPort < 1 || sshdPort > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535");
            }
            if (StringUtils.isBlank(listenHost) || StringUtils.isBlank(sshdHost)) {
                throw new IllegalArgumentException("Host is required");
            }
            AppSettings settings = identityService.ensureStation(settingsService.get());
            settings.setTunnelClientEnabled(enabled);
            settings.setTunnelClientServer(StringUtils.trimToEmpty(server));
            settings.setTunnelClientToken(StringUtils.trimToEmpty(token));
            settings.setTunnelClientFingerprint(StringUtils.trimToEmpty(fingerprint));
            settings.setTunnelClientListenHost(listenHost.trim());
            settings.setTunnelClientListenPort(listenPort);
            settings.setTunnelClientSshdHost(sshdHost.trim());
            settings.setTunnelClientSshdPort(sshdPort);
            settingsService.save(settings);
            clientRuntime.restart(settings);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save the connection", ex);
        }
    }

    @Override
    public void savePeer(String uuid, boolean autoConnect) throws AdminRpcException {
        try {
            if (!TunnelFrames.isUuid(StringUtils.trimToEmpty(uuid))) {
                throw new IllegalArgumentException("Station code must be a UUID");
            }
            peerService.save(uuid.trim(), autoConnect);
            clientRuntime.reloadPeers();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save the connection", ex);
        }
    }

    @Override
    public void deletePeer(long id) throws AdminRpcException {
        try {
            String uuid = peerService.list().stream()
                    .filter(peer -> peer.getId() != null && peer.getId() == id)
                    .map(TunnelPeer::getPeerUuid)
                    .findFirst()
                    .orElse("");
            peerService.delete(id);
            if (!uuid.isEmpty() && uuid.equals(clientRuntime.status().activePeer())) {
                clientRuntime.disconnect();
            }
            clientRuntime.reloadPeers();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete the connection", ex);
        }
    }

    @Override
    public void connectPeer(String uuid) throws AdminRpcException {
        try {
            clientRuntime.connect(StringUtils.trimToEmpty(uuid));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to connect", ex);
        }
    }

    @Override
    public void disconnectPeer() throws AdminRpcException {
        try {
            clientRuntime.disconnect();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to disconnect", ex);
        }
    }

    private TunnelPageGWTDTO page(AppSettings settings) {
        TunnelPageGWTDTO dto = new TunnelPageGWTDTO();
        dto.setRelayEnabled(settings.isTunnelRelayEnabled());
        dto.setRelayBindHost(settings.getTunnelRelayBindHost());
        dto.setRelayPort(settings.getTunnelRelayPort());
        dto.setBindHostOptions(new ArrayList<>(LocalBindAddresses.optionsIncluding(settings.getTunnelRelayBindHost())));
        dto.setFingerprint(tlsService.leafFingerprint(settings));
        for (TunnelRelayToken token : tokenService.tokens()) {
            TunnelTokenRowGWTDTO row = new TunnelTokenRowGWTDTO();
            row.setId(token.getId());
            row.setToken(token.getToken());
            row.setDescription(token.getDescription());
            dto.getTokens().add(row);
        }
        dto.setRelayRunning(relayRuntime.running());
        for (TunnelRelayAllow allow : allowService.allows()) {
            dto.getAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        Set<String> online = relayRuntime.online();
        for (TunnelStation station : stationService.list()) {
            TunnelStationRowGWTDTO row = new TunnelStationRowGWTDTO();
            row.setUuid(station.getUuid());
            row.setOnline(online.contains(station.getUuid()));
            dto.getStations().add(row);
        }
        dto.setStationUuid(settings.getTunnelStationUuid());
        dto.setClientEnabled(settings.isTunnelClientEnabled());
        dto.setClientServer(settings.getTunnelClientServer());
        dto.setClientToken(settings.getTunnelClientToken());
        dto.setClientFingerprint(settings.getTunnelClientFingerprint());
        dto.setListenHost(settings.getTunnelClientListenHost());
        dto.setListenPort(settings.getTunnelClientListenPort());
        dto.setSshdHost(settings.getTunnelClientSshdHost());
        dto.setSshdPort(settings.getTunnelClientSshdPort());
        TunnelClientRuntime.Status status = clientRuntime.status();
        dto.setClientConnected(status.connected());
        dto.setClientRefused(status.refused());
        dto.setIncomingPeer(status.incomingPeer());
        for (TunnelPeer peer : peerService.list()) {
            TunnelPeerRowGWTDTO row = new TunnelPeerRowGWTDTO();
            row.setId(peer.getId());
            row.setUuid(peer.getPeerUuid());
            row.setAutoConnect(peer.isAutoConnect());
            row.setState(peerState(peer, status, settings.getTunnelClientListenHost()));
            dto.getPeers().add(row);
        }
        return dto;
    }

    private static String peerState(TunnelPeer peer, TunnelClientRuntime.Status status, String listenHost) {
        if (peer.getPeerUuid().equals(status.activePeer()) && status.listening()) {
            String host = StringUtils.isBlank(listenHost) ? "127.0.0.1" : listenHost.trim();
            return "connected, ssh -p " + status.localPort() + " user@" + host;
        }
        if (peer.getPeerUuid().equals(status.activePeer()) || peer.isAutoConnect()) {
            return "waiting";
        }
        return "";
    }
}
