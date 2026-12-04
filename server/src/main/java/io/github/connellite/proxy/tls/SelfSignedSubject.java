package io.github.connellite.proxy.tls;

import org.apache.commons.lang3.StringUtils;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;

import java.util.Locale;

/**
 * Optional subject fields of a self-signed certificate, the ones {@code openssl req} asks for.
 * The common name is always the server or site name. Blank fields are left out.
 */
public record SelfSignedSubject(String country,
                                String state,
                                String locality,
                                String organization,
                                String unit,
                                String email) {

    public static final SelfSignedSubject EMPTY = new SelfSignedSubject(null, null, null, null, null, null);

    private static final int MAX_LENGTH = 64;
    private static final int MAX_EMAIL_LENGTH = 128;

    /** Trims, drops blanks and checks lengths; the country must be two letters. */
    public static SelfSignedSubject of(String country, String state, String locality,
                                       String organization, String unit, String email) {
        String code = StringUtils.trimToNull(country);
        if (code != null) {
            code = code.toUpperCase(Locale.ROOT);
            if (code.length() != 2 || !Character.isLetter(code.charAt(0)) || !Character.isLetter(code.charAt(1))) {
                throw new IllegalArgumentException("Country must be a two-letter code, for example RU or US");
            }
        }
        String address = StringUtils.trimToNull(email);
        if (address != null && (address.length() > MAX_EMAIL_LENGTH || address.indexOf('@') <= 0
                || StringUtils.containsWhitespace(address))) {
            throw new IllegalArgumentException("Certificate email is invalid");
        }
        return new SelfSignedSubject(code, text(state, "State"), text(locality, "Locality"),
                text(organization, "Organization"), text(unit, "Organizational unit"), address);
    }

    public X500Name toX500Name(String commonName) {
        X500NameBuilder builder = new X500NameBuilder(BCStyle.INSTANCE);
        if (!StringUtils.isEmpty(country)) {
            builder.addRDN(BCStyle.C, country);
        }
        if (!StringUtils.isEmpty(state)) {
            builder.addRDN(BCStyle.ST, state);
        }
        if (!StringUtils.isEmpty(locality)) {
            builder.addRDN(BCStyle.L, locality);
        }
        if (!StringUtils.isEmpty(organization)) {
            builder.addRDN(BCStyle.O, organization);
        }
        if (!StringUtils.isEmpty(unit)) {
            builder.addRDN(BCStyle.OU, unit);
        }
        builder.addRDN(BCStyle.CN, commonName);
        if (!StringUtils.isEmpty(email)) {
            builder.addRDN(BCStyle.EmailAddress, email);
        }
        return builder.build();
    }

    private static String text(String raw, String label) {
        String value = StringUtils.trimToNull(raw);
        if (value != null && value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(label + " is longer than " + MAX_LENGTH + " characters");
        }
        return value;
    }
}
