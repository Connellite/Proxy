package io.github.connellite.proxy.model;

/** How DNS answers a name, and whether the TCP relay accepts it. */
public enum RelayRouteMode {
    /** DNS returns this server's address. The TCP relay connects to the upstream. */
    RELAY,
    /** DNS returns {@code answerAddress}. The TCP relay does not accept the name. */
    ADDRESS,
    /**
     * DNS returns this server's address. The site listener ends TLS with the name's own certificate
     * and sends plain HTTP to the upstream. The TCP relay does not accept the name.
     */
    HTTPS;

    /** True when DNS answers the name with this server's advertised address. */
    public boolean answersWithThisServer() {
        return this == RELAY || this == HTTPS;
    }
}
