package io.github.connellite.proxy.decoy;

import java.time.Instant;

/** The favicon file in the decoy directory, if one has been uploaded. */
public record StoredFavicon(String name, String contentType, byte[] bytes, long size, Instant modified) {
}
