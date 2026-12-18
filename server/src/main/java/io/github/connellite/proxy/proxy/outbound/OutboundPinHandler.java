package io.github.connellite.proxy.proxy.outbound;

import io.netty.channel.AddressedEnvelope;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;

import java.io.IOException;
import java.net.SocketAddress;

/**
 * Pins a datagram channel on its first outbound write. {@code NioDatagramChannel} is final,
 * so the option cannot be applied from a subclass.
 */
public final class OutboundPinHandler extends ChannelOutboundHandlerAdapter {

    private boolean pinned;

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        if (!pinned) {
            SocketAddress remote = null;
            if (msg instanceof AddressedEnvelope<?, ?> envelope) {
                Object recipient = envelope.recipient();
                if (recipient instanceof SocketAddress address) {
                    remote = address;
                }
            }
            if (remote == null) {
                remote = ctx.channel().remoteAddress();
            }
            try {
                OutboundRoute.pin(ctx.channel(), remote);
                pinned = true;
            } catch (IOException ex) {
                promise.setFailure(ex);
                return;
            }
        }
        ctx.write(msg, promise);
    }
}
