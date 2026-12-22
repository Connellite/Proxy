package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface SitesMessages extends Messages {

    @Key("tabSites")
    String tabSites();

    @Key("listener")
    String listener();

    @Key("enableSites")
    String enableSites();

    @Key("proxyRedirect")
    String proxyRedirect();

    @Key("sitesBind")
    String sitesBind();

    @Key("sitesPort")
    String sitesPort();

    @Key("sitesHint")
    String sitesHint();

    @Key("runtime")
    String runtime(String state);

    @Key("saveListener")
    String saveListener();

    @Key("listenerSaved")
    String listenerSaved();

    @Key("site")
    String site();

    @Key("publicName")
    String publicName();

    @Key("publicNameHint")
    String publicNameHint();

    @Key("upstreamHost")
    String upstreamHost();

    @Key("upstreamHostHint")
    String upstreamHostHint();

    @Key("upstreamPort")
    String upstreamPort();

    @Key("upstreamPortHint")
    String upstreamPortHint();

    @Key("certificate")
    String certificate();

    @Key("acmeHint")
    String acmeHint();

    @Key("selfSignedHint")
    String selfSignedHint();

    @Key("acmeTermsMissing")
    String acmeTermsMissing();

    @Key("acmeOrder")
    String acmeOrder();

    @Key("acmeOrdering")
    String acmeOrdering();

    @Key("acmeOrderQueued")
    String acmeOrderQueued();

    @Key("acmeSaveFirst")
    String acmeSaveFirst();

    @Key("acmeError")
    String acmeError(String error);

    @Key("noCertificate")
    String noCertificate();

    @Key("networks")
    String networks();

    @Key("networksHint")
    String networksHint();

    @Key("networkPlaceholder")
    String networkPlaceholder();

    @Key("enterNetwork")
    String enterNetwork();

    @Key("headers")
    String headers();

    @Key("headersHint")
    String headersHint();

    @Key("headerName")
    String headerName();

    @Key("headerValue")
    String headerValue();

    @Key("headerNamePlaceholder")
    String headerNamePlaceholder();

    @Key("headerValuePlaceholder")
    String headerValuePlaceholder();

    @Key("enterHeaderName")
    String enterHeaderName();

    @Key("headerListed")
    String headerListed(String name);

    @Key("remove")
    String remove(String item);

    @Key("saveSite")
    String saveSite();

    @Key("newSite")
    String newSite();

    @Key("siteSaved")
    String siteSaved();

    @Key("siteDeleted")
    String siteDeleted();

    @Key("deleteConfirm")
    String deleteConfirm(String name);

    @Key("sites")
    String sites();

    @Key("rowHint")
    String rowHint();

    @Key("noSites")
    String noSites();

    @Key("colName")
    String colName();

    @Key("colUpstream")
    String colUpstream();

    @Key("colCertificate")
    String colCertificate();

    @Key("colNetworks")
    String colNetworks();

    @Key("colEnabled")
    String colEnabled();

    @Key("certificateUntil")
    String certificateUntil(String source, String notAfter);

    @Key("certificateMissing")
    String certificateMissing(String source);

    @Key("anyNetwork")
    String anyNetwork();
}
