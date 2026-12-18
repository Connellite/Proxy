package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface TunnelMessages extends Messages {

    @Key("title")
    String title();

    @Key("hint")
    String hint();

    @Key("tabRelay")
    String tabRelay();

    @Key("tabConnection")
    String tabConnection();

    @Key("listener")
    String listener();

    @Key("access")
    String access();

    @Key("connection")
    String connection();

    @Key("relayEnabled")
    String relayEnabled();

    @Key("address")
    String address();

    @Key("port")
    String port();

    @Key("relayToken")
    String relayToken();

    @Key("newToken")
    String newToken();

    @Key("fingerprint")
    String fingerprint();

    @Key("noCertificate")
    String noCertificate();

    @Key("networks")
    String networks();

    @Key("networkHint")
    String networkHint();

    @Key("stations")
    String stations();

    @Key("code")
    String code();

    @Key("state")
    String state();

    @Key("online")
    String online();

    @Key("offline")
    String offline();

    @Key("connectToRelay")
    String connectToRelay();

    @Key("relayAddress")
    String relayAddress();

    @Key("localHost")
    String localHost();

    @Key("localPort")
    String localPort();

    @Key("forwards")
    String forwards();

    @Key("forwardHint")
    String forwardHint();

    @Key("label")
    String label();

    @Key("targetHost")
    String targetHost();

    @Key("targetPort")
    String targetPort();

    @Key("target")
    String target();

    @Key("how")
    String how();

    @Key("forwardSaved")
    String forwardSaved();

    @Key("forwardDeleted")
    String forwardDeleted();

    @Key("dialAllow")
    String dialAllow();

    @Key("dialAllowHint")
    String dialAllowHint();

    @Key("dialSaved")
    String dialSaved();

    @Key("dialDeleted")
    String dialDeleted();

    @Key("thisStation")
    String thisStation();

    @Key("saved")
    String saved();

    @Key("whenBoth")
    String whenBoth();

    @Key("connect")
    String connect();

    @Key("peerCode")
    String peerCode();

    @Key("password")
    String password();

    @Key("show")
    String show();

    @Key("hide")
    String hide();

    @Key("newPassword")
    String newPassword();

    @Key("change")
    String change();

    @Key("passwordChanged")
    String passwordChanged();

    @Key("incoming")
    String incoming(String uuid);

    @Key("clientOffline")
    String clientOffline();

    @Key("clientRefused")
    String clientRefused();

    @Key("settingsSaved")
    String settingsSaved();

    @Key("description")
    String description();

    @Key("tokenAdded")
    String tokenAdded();

    @Key("tokenDeleted")
    String tokenDeleted();

    @Key("networkSaved")
    String networkSaved();

    @Key("networkDeleted")
    String networkDeleted();

    @Key("peerSaved")
    String peerSaved();

    @Key("peerDeleted")
    String peerDeleted();

    @Key("peerConnecting")
    String peerConnecting();

    @Key("clipboard")
    String clipboard();

    @Key("clipboardHint")
    String clipboardHint();

    @Key("clipboardEnabled")
    String clipboardEnabled();
}
