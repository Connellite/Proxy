package io.github.connellite.proxy.client.rpc.dto;

/**
 * Optional subject fields of a self-signed certificate, shared by the server certificate and site certificates.
 * The common name is always the server or site name.
 */
public interface SelfSignedSubjectGWT {

    String getSubjectCountry();

    void setSubjectCountry(String subjectCountry);

    String getSubjectState();

    void setSubjectState(String subjectState);

    String getSubjectLocality();

    void setSubjectLocality(String subjectLocality);

    String getSubjectOrganization();

    void setSubjectOrganization(String subjectOrganization);

    String getSubjectUnit();

    void setSubjectUnit(String subjectUnit);

    String getSubjectEmail();

    void setSubjectEmail(String subjectEmail);
}
