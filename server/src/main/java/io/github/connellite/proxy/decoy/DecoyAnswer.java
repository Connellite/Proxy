package io.github.connellite.proxy.decoy;

import io.netty.handler.codec.http.HttpResponseStatus;

/** One HTTP response the decoy site can write. */
public record DecoyAnswer(HttpResponseStatus status, String contentType, byte[] body) {
}
