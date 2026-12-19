package io.github.connellite.proxy.proxy.outbound.routing;

import io.netty.channel.AddressedEnvelope;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.net.SocketAddress;

/**
 * Pins a datagram channel on its first outbound write. {@code NioDatagramChannel} is final,
 * so the option cannot be applied from a subclass.
 */
final class OutboundPinHandler extends ChannelOutboundHandlerAdapter {

    private final OutboundRouting routing;
    private boolean pinned;

    OutboundPinHandler(OutboundRouting routing) {
        this.routing = routing;
    }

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
                routing.pin(ctx.channel(), remote);
                pinned = true;
            } catch (IOException ex) {
                ReferenceCountUtil.release(msg);
                promise.setFailure(ex);
                return;
            }
        }
        ctx.write(msg, promise);
    }
}
