package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;

/**
 * SSH sign-in methods: local accounts, AD (Kerberos) only, or both.
 */
public enum SshAuthModeGWT implements IsSerializable {

    LOCAL,
    AD,
    MIX;

    public static SshAuthModeGWT fromWire(String value) {
        if (value == null || value.isEmpty()) {
            return LOCAL;
        }
        try {
            return SshAuthModeGWT.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return LOCAL;
        }
    }
}
