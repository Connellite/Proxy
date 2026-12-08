package io.github.connellite.proxy.tunnel;

/**
 * Where the asking station listens for {@code ssh}, and where the other station dials its own sshd.
 * Production is {@code 127.0.0.1:2222} and {@code 127.0.0.1:22}. Tests pass other ports.
 */
public record TunnelEnds(String visitorHost, int visitorPort, String agentHost, int agentPort) {

    public static TunnelEnds production() {
        return new TunnelEnds("127.0.0.1", 2222, "127.0.0.1", 22);
    }
}
