package io.github.connellite.proxy.model;

/** Where a published site's certificate comes from. */
public enum SiteCertificateSource {
    /** PEM pasted in the form or read from a file path. */
    MANUAL,
    /** Ordered over HTTP-01 with the account from the Encryption page. */
    ACME
}
