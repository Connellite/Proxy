package io.github.connellite.proxy.login;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface LoginMessages extends Messages {

    @Key("language")
    String language();

    @Key("adminTitle")
    String adminTitle();

    @Key("adminHeading")
    String adminHeading();

    @Key("adminHint")
    String adminHint();

    @Key("adminError")
    String adminError();

    @Key("adminLocked")
    String adminLocked();

    @Key("adminLogout")
    String adminLogout();

    @Key("webProxyHeading")
    String webProxyHeading();

    @Key("webProxyDenied")
    String webProxyDenied();

    @Key("webProxyLimited")
    String webProxyLimited();

    @Key("username")
    String username();

    @Key("password")
    String password();

    @Key("signIn")
    String signIn();
}
