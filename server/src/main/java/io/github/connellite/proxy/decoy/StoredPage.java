package io.github.connellite.proxy.decoy;

import java.time.Instant;

/** One Markdown file read from the decoy directory. */
public record StoredPage(String name, byte[] bytes, long size, Instant modified) {
}
