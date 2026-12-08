package io.github.connellite.proxy.tunnel.connection;

/**
 * Where this station listens for {@code ssh}, and where it dials its own sshd.
 * Defaults are {@code 127.0.0.1:2222} and {@code 127.0.0.1:22}. Tests pass other ports.
 */
public record TunnelEnds(String visitorHost, int visitorPort, String agentHost, int agentPort) {

    public static TunnelEnds production() {
        return new TunnelEnds("127.0.0.1", 2222, "127.0.0.1", 22);
    }
}
