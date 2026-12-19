package io.github.connellite.proxy.proxy.outbound.tweaks;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloSplitMode;
import io.netty.channel.ChannelPipeline;

/**
 * DPI tweaks for sockets this proxy opens to an upstream, read once per connection.
 */
public record OutboundTweaks(boolean tunnelSplit, ClientHelloSplitMode tunnelMode,
                      int tunnelPosition, boolean upstreamSplit, ClientHelloSplitMode upstreamMode,
                      int upstreamPosition, boolean httpHeaderMangle
) {

    public static OutboundTweaks from(AppSettings settings) {
        return new OutboundTweaks(
                settings.isClientHelloSplitTunnelEnabled(),
                ClientHelloSplitMode.fromWire(settings.getClientHelloSplitTunnelMode()),
                settings.getClientHelloSplitTunnelPosition(),
                settings.isClientHelloSplitUpstreamEnabled(),
                ClientHelloSplitMode.fromWire(settings.getClientHelloSplitUpstreamMode()),
                settings.getClientHelloSplitUpstreamPosition(),
                settings.isHttpHeaderMangleEnabled());
    }

    /**
     * Puts the tweak handlers at the socket end of {@code pipeline} and marks the channel for
     * {@link HttpHeaderMangleEncoder#forChannel}.
     *
     * @param upstreamTls {@code true} for an HTTPS upstream: the first handshake record on this socket is the one
     *                    to cut and HTTP inside it is encrypted; otherwise the upstream handshake calls
     *                    {@link ClientHelloSplitHandler#arm}
     */
    public void install(ChannelPipeline pipeline, boolean upstreamTls) {
        if (httpHeaderMangle && !upstreamTls) {
            HttpHeaderMangleEncoder.enable(pipeline.channel());
        }
        if (upstreamTls) {
            if (upstreamSplit) {
                pipeline.addFirst(new ClientHelloSplitHandler(upstreamMode, upstreamPosition, true));
            }
        } else if (tunnelSplit) {
            pipeline.addFirst(new ClientHelloSplitHandler(tunnelMode, tunnelPosition, false));
        }
    }

    /** Activate the tunnel split only after the proxy handshake has completed. */
    public static void armTunnel(ChannelPipeline pipeline) {
        ClientHelloSplitHandler.arm(pipeline);
    }
}
