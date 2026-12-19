package io.github.connellite.proxy.proxy.outbound.dns;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.outbound.routing.OutboundRouting;
import io.github.connellite.proxy.proxy.outbound.routing.OutboundRouting.Selected;
import io.netty.resolver.AddressResolverGroup;
import org.xbill.DNS.Type;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** Uses system DNS unless a DNS server and outbound adapter are enabled. */
public final class OutboundDnsResolver {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private final ConcurrentHashMap<CacheKey, CachedAddress> cache = new ConcurrentHashMap<>();
    private final PinnedDnsResolverGroup group = new PinnedDnsResolverGroup(this);
    private final Supplier<AppSettings> settings;
    private final IntSupplier timeout;
    private final PinnedDnsQuery query;
    private final LongSupplier clock;

    public OutboundDnsResolver(Supplier<AppSettings> settings, IntSupplier timeout) {
        this(settings, timeout, new PinnedDnsQuery(), System::nanoTime);
    }

    OutboundDnsResolver(Supplier<AppSettings> settings, IntSupplier timeout, PinnedDnsQuery query, LongSupplier clock) {
        this.settings = settings;
        this.timeout = timeout;
        this.query = query;
        this.clock = clock;
    }

    public AddressResolverGroup<InetSocketAddress> resolverGroup() {
        return group;
    }

    public boolean enabled() {
        return enabled(settings.get());
    }

    private static boolean enabled(AppSettings config) {
        String name = config.getOutboundInterface();
        return config.isOutboundInterfaceDns() && name != null && !name.trim().isEmpty();
    }

    public InetSocketAddress resolveNow(String host, int port) throws IOException {
        if (InetAddresses.isInetAddress(host)) {
            return new InetSocketAddress(InetAddresses.forString(host), port);
        }
        AppSettings config = settings.get();
        if (!enabled(config)) {
            return new InetSocketAddress(InetAddress.getByName(host), port);
        }
        Selected selected = OutboundRouting.open(config.getOutboundInterface().trim());
        return new InetSocketAddress(lookup(host, selected, config.getOutboundInterfaceDnsServer()), port);
    }

    InetAddress lookup(String host, Selected selected, String server) throws IOException {
        CacheKey key = new CacheKey(selected.name(), server, host.toLowerCase(Locale.ROOT));
        long now = clock.getAsLong();
        CachedAddress cached = cache.get(key);
        if (cached != null && cached.expiresAtNanos > now) {
            return cached.address;
        }
        if (cache.size() > 256) {
            cache.clear();
        }
        InetAddress serverAddress = InetAddresses.forString(server);
        InetAddress address = query(host, selected, serverAddress);
        cache.put(key, new CachedAddress(address, now + CACHE_TTL.toNanos()));
        return address;
    }

    private InetAddress query(String host, Selected selected, InetAddress server) throws IOException {
        int timeoutMs = Math.max(1, timeout.getAsInt());
        InetAddress found = null;
        if (selected.ipv4() != null) {
            found = query.lookup(host, Type.A, server, timeoutMs, selected);
        }
        if (found == null && selected.ipv6() != null) {
            found = query.lookup(host, Type.AAAA, server, timeoutMs, selected);
        }
        if (found == null) {
            throw new UnknownHostException(host);
        }
        return found;
    }

    private record CacheKey(String adapter, String server, String host) {
    }

    private record CachedAddress(InetAddress address, long expiresAtNanos) {
    }
}
