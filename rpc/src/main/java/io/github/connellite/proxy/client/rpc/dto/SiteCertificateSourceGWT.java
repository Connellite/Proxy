package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;

/** Where a published site's certificate comes from. */
public enum SiteCertificateSourceGWT implements IsSerializable {
    MANUAL,
    ACME,
    SELF_SIGNED
}
