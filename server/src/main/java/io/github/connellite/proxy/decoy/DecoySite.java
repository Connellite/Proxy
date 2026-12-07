package io.github.connellite.proxy.decoy;

import io.netty.handler.codec.http.HttpMethod;

/**
 * The in-memory decoy site. Inactive means the proxy closes the socket instead of answering.
 */
public interface DecoySite {

    boolean active();

    DecoyAnswer answer(HttpMethod method, String uri);
}
