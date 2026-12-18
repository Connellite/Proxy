package io.github.connellite.proxy.proxy.outbound;

import io.netty.resolver.AddressResolver;
import io.netty.resolver.AddressResolverGroup;
import io.netty.resolver.AbstractAddressResolver;
import io.netty.util.concurrent.EventExecutor;
import io.netty.util.concurrent.Promise;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Resolves names off the event loop. {@link OutboundRoute#resolveNow} sends the query on the
 * selected interface while the DNS option is on, and uses the system resolver otherwise.
 */
final class PinnedDnsResolverGroup extends AddressResolverGroup<InetSocketAddress> {

    static final PinnedDnsResolverGroup INSTANCE = new PinnedDnsResolverGroup();

    private PinnedDnsResolverGroup() {
    }

    @Override
    protected AddressResolver<InetSocketAddress> newResolver(EventExecutor executor) {
        return new Resolver(executor);
    }

    private static final class Resolver extends AbstractAddressResolver<InetSocketAddress> {

        private Resolver(EventExecutor executor) {
            super(executor);
        }

        @Override
        protected boolean doIsResolved(InetSocketAddress address) {
            return !address.isUnresolved();
        }

        @Override
        protected void doResolve(InetSocketAddress unresolved, Promise<InetSocketAddress> promise) {
            complete(unresolved, promise);
        }

        @Override
        protected void doResolveAll(InetSocketAddress unresolved, Promise<List<InetSocketAddress>> promise) {
            Promise<InetSocketAddress> one = executor().newPromise();
            one.addListener(future -> {
                if (future.isSuccess()) {
                    promise.setSuccess(List.of(one.getNow()));
                } else {
                    promise.setFailure(future.cause());
                }
            });
            complete(unresolved, one);
        }

        private void complete(InetSocketAddress unresolved, Promise<InetSocketAddress> promise) {
            String host = unresolved.getHostString();
            int port = unresolved.getPort();
            CompletableFuture.supplyAsync(() -> {
                try {
                    return OutboundRoute.resolveNow(host, port);
                } catch (IOException ex) {
                    throw new CompletionException(ex);
                }
            }).whenComplete((address, error) -> executor().execute(() -> {
                if (promise.isDone()) {
                    return;
                }
                if (error != null) {
                    Throwable cause = error instanceof CompletionException && error.getCause() != null
                            ? error.getCause()
                            : error;
                    promise.setFailure(cause);
                } else {
                    promise.setSuccess(address);
                }
            }));
        }
    }
}
