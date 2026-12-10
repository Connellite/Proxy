package io.github.connellite.proxy.tunnel.connection;

/** One listen socket and the target the other station is asked to dial. */
public record ForwardBinding(String label, String listenHost, int listenPort, String targetHost, int targetPort) {
}
