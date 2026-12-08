package io.github.connellite.proxy.tunnel.relay;

/**
 * Called after a station token is accepted. A rejected hello never reaches this.
 */
public interface TunnelStationStore {

    void remember(String uuid);

    TunnelStationStore NONE = uuid -> {};
}
