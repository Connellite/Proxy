package io.github.connellite.proxy.proxy.ssh;

import java.util.Locale;

/**
 * Which SSH user-auth methods the listener offers.
 */
public enum SshAuthMode {

    /** Password, public key and keyboard-interactive against local accounts. */
    LOCAL,
    /** AD users only: Kerberos {@code gssapi-with-mic} or AD password, authorized by AD group. */
    AD,
    /** Both of the above. */
    MIX;

    public boolean allowsLocal() {
        return this != AD;
    }

    public boolean allowsDomain() {
        return this != LOCAL;
    }

    public static SshAuthMode fromWire(String value) {
        if (value == null || value.isBlank()) {
            return LOCAL;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return LOCAL;
        }
    }
}
