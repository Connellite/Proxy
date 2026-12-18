package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface UpstreamMessages extends Messages {

    @Key("title")
    String title();

    @Key("useDirect")
    String useDirect();

    @Key("addUpstream")
    String addUpstream();

    @Key("hint")
    String hint();

    @Key("activeDirect")
    String activeDirect();

    @Key("activeNamed")
    String activeNamed(String name);

    @Key("colName")
    String colName();

    @Key("colType")
    String colType();

    @Key("colEndpoint")
    String colEndpoint();

    @Key("colAuth")
    String colAuth();

    @Key("colStatus")
    String colStatus();

    @Key("colActions")
    String colActions();

    @Key("selected")
    String selected();

    @Key("idle")
    String idle();

    @Key("noProxies")
    String noProxies();

    @Key("usingDirect")
    String usingDirect();

    @Key("upstreamSelected")
    String upstreamSelected(String name);

    @Key("deleteConfirm")
    String deleteConfirm(String name);

    @Key("deleted")
    String deleted();

    @Key("titleNew")
    String titleNew();

    @Key("titleEdit")
    String titleEdit();

    @Key("name")
    String name();

    @Key("type")
    String type();

    @Key("host")
    String host();

    @Key("port")
    String port();

    @Key("username")
    String username();

    @Key("password")
    String password();

    @Key("sshHint")
    String sshHint();

    @Key("passwordSaved")
    String passwordSaved();

    @Key("sshPasswordEmpty")
    String sshPasswordEmpty();

    @Key("passwordEmpty")
    String passwordEmpty();

    @Key("created")
    String created();

    @Key("updated")
    String updated();

    @Key("typeHttp")
    String typeHttp();

    @Key("typeHttps")
    String typeHttps();

    @Key("typeSocks5")
    String typeSocks5();

    @Key("typeSsh")
    String typeSsh();

    @Key("outbound")
    String outbound();

    @Key("outboundTtl")
    String outboundTtl();

    @Key("outboundTtlHint")
    String outboundTtlHint();

    @Key("outboundInterface")
    String outboundInterface();

    @Key("outboundInterfaceHint")
    String outboundInterfaceHint();

    @Key("outboundInterfaceSystem")
    String outboundInterfaceSystem();

    @Key("outboundInterfaceDns")
    String outboundInterfaceDns();

    @Key("outboundInterfaceDnsHint")
    String outboundInterfaceDnsHint();

    @Key("outboundInterfaceDnsServer")
    String outboundInterfaceDnsServer();

    @Key("clientHelloSplitTunnel")
    String clientHelloSplitTunnel();

    @Key("clientHelloSplitTunnelHint")
    String clientHelloSplitTunnelHint();

    @Key("clientHelloSplitUpstream")
    String clientHelloSplitUpstream();

    @Key("clientHelloSplitUpstreamHint")
    String clientHelloSplitUpstreamHint();

    @Key("clientHelloSplitMode")
    String clientHelloSplitMode();

    @Key("clientHelloSplitPosition")
    String clientHelloSplitPosition();

    @Key("clientHelloSplitPositionHint")
    String clientHelloSplitPositionHint();

    @Key("splitFixed")
    String splitFixed();

    @Key("splitBeforeSni")
    String splitBeforeSni();

    @Key("splitAfterSni")
    String splitAfterSni();

    @Key("splitMiddleSni")
    String splitMiddleSni();

    @Key("splitRandomSni")
    String splitRandomSni();

    @Key("httpHeaderMangle")
    String httpHeaderMangle();

    @Key("httpHeaderMangleHint")
    String httpHeaderMangleHint();

    @Key("saveOutbound")
    String saveOutbound();

    @Key("outboundSaved")
    String outboundSaved();
}
