package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;

@DefaultLocale("en")
public interface UsersMessages extends Messages {

    @Key("title")
    String title();

    @Key("addUser")
    String addUser();

    @Key("rolesHint")
    String rolesHint();

    @Key("colUsername")
    String colUsername();

    @Key("colRoles")
    String colRoles();

    @Key("colStatus")
    String colStatus();

    @Key("colConn")
    String colConn();

    @Key("colSpeed")
    String colSpeed();

    @Key("colExpires")
    String colExpires();

    @Key("colTraffic")
    String colTraffic();

    @Key("colLastUsed")
    String colLastUsed();

    @Key("colActions")
    String colActions();

    @Key("noAccounts")
    String noAccounts();

    @Key("recentConnections")
    String recentConnections();

    @Key("colTime")
    String colTime();

    @Key("colUser")
    String colUser();

    @Key("colProto")
    String colProto();

    @Key("colClient")
    String colClient();

    @Key("colUp")
    String colUp();

    @Key("colDown")
    String colDown();

    @Key("colResult")
    String colResult();

    @Key("colElapsed")
    String colElapsed();

    @Key("noConnections")
    String noConnections();

    @Key("roleAdmin")
    String roleAdmin();

    @Key("roleUser")
    String roleUser();

    @Key("statusActive")
    String statusActive();

    @Key("statusDisabled")
    String statusDisabled();

    @Key("statusExpired")
    String statusExpired();

    @Key("statusQuota")
    String statusQuota();

    @Key("statusInactive")
    String statusInactive();

    @Key("ssh")
    String ssh();

    @Key("resetTraffic")
    String resetTraffic();

    @Key("disable")
    String disable();

    @Key("enable")
    String enable();

    @Key("resetTrafficConfirm")
    String resetTrafficConfirm(String userId);

    @Key("deleteUserConfirm")
    String deleteUserConfirm();

    @Key("trafficReset")
    String trafficReset();

    @Key("userDisabled")
    String userDisabled();

    @Key("userEnabled")
    String userEnabled();

    @Key("userDeleted")
    String userDeleted();

    @Key("titleNew")
    String titleNew();

    @Key("titleEdit")
    String titleEdit();

    @Key("titleUser")
    String titleUser();

    @Key("username")
    String username();

    @Key("password")
    String password();

    @Key("passwordKeep")
    String passwordKeep();

    @Key("locked")
    String locked();

    @Key("lockedHint")
    String lockedHint();

    @Key("adminUi")
    String adminUi();

    @Key("userProxy")
    String userProxy();

    @Key("roles")
    String roles();

    @Key("rolesFormHint")
    String rolesFormHint();

    @Key("rolesFromAdHint")
    String rolesFromAdHint();

    @Key("maxConnections")
    String maxConnections();

    @Key("trafficLimit")
    String trafficLimit();

    @Key("trafficLimitHint")
    String trafficLimitHint();

    @Key("uploadLimit")
    String uploadLimit();

    @Key("uploadHint")
    String uploadHint();

    @Key("downloadLimit")
    String downloadLimit();

    @Key("downloadHint")
    String downloadHint();

    @Key("expires")
    String expires();

    @Key("userCreated")
    String userCreated();

    @Key("userUpdated")
    String userUpdated();

    @Key("tabAccounts")
    String tabAccounts();

    @Key("tabDirectory")
    String tabDirectory();

    @Key("colExternalName")
    String colExternalName();

    @Key("externalName")
    String externalName();

    @Key("externalNameHint")
    String externalNameHint();

    @Key("sshAuthMode")
    String sshAuthMode();

    @Key("sshAuthModeHint")
    String sshAuthModeHint();

    @Key("modeLocal")
    String modeLocal();

    @Key("modeAd")
    String modeAd();

    @Key("modeMix")
    String modeMix();

    @Key("kerberos")
    String kerberos();

    @Key("krbKeytab")
    String krbKeytab();

    @Key("krbKeytabHint")
    String krbKeytabHint();

    @Key("krbSpn")
    String krbSpn();

    @Key("krbSpnHint")
    String krbSpnHint();

    @Key("krbRealm")
    String krbRealm();

    @Key("krbRealmHint")
    String krbRealmHint();

    @Key("ldapConnection")
    String ldapConnection();

    @Key("ldapUrl")
    String ldapUrl();

    @Key("ldapUrlHint")
    String ldapUrlHint();

    @Key("ldapBaseDn")
    String ldapBaseDn();

    @Key("ldapBaseDnHint")
    String ldapBaseDnHint();

    @Key("ldapAnonymous")
    String ldapAnonymous();

    @Key("ldapBindDn")
    String ldapBindDn();

    @Key("ldapBindDnHint")
    String ldapBindDnHint();

    @Key("ldapBindPassword")
    String ldapBindPassword();

    @Key("ldapBindPasswordKeep")
    String ldapBindPasswordKeep();

    @Key("ldapStartTls")
    String ldapStartTls();

    @Key("ldapSearch")
    String ldapSearch();

    @Key("ldapGroupFilter")
    String ldapGroupFilter();

    @Key("ldapGroupFilterHint")
    String ldapGroupFilterHint();

    @Key("ldapUserGroupsFilter")
    String ldapUserGroupsFilter();

    @Key("ldapUserGroupsFilterHint")
    String ldapUserGroupsFilterHint();

    @Key("ldapGroupByNameFilter")
    String ldapGroupByNameFilter();

    @Key("ldapGroupByNameFilterHint")
    String ldapGroupByNameFilterHint();

    @Key("ldapUserFilter")
    String ldapUserFilter();

    @Key("ldapUserFilterHint")
    String ldapUserFilterHint();

    @Key("ldapExternalIdAttribute")
    String ldapExternalIdAttribute();

    @Key("ldapExternalIdBinary")
    String ldapExternalIdBinary();

    @Key("ldapUsernameAttribute")
    String ldapUsernameAttribute();

    @Key("ldapUsernameAttributeHint")
    String ldapUsernameAttributeHint();

    @Key("ldapStripRealm")
    String ldapStripRealm();

    @Key("testConnection")
    String testConnection();

    @Key("directorySaved")
    String directorySaved();

    @Key("directoryStatus")
    String directoryStatus();

    @Key("keytabOk")
    String keytabOk();

    @Key("keytabProblem")
    String keytabProblem(String message);

    @Key("ldapLastError")
    String ldapLastError(String at, String message);

    @Key("ldapLastSuccess")
    String ldapLastSuccess(String at);

    @Key("ldapNoRequests")
    String ldapNoRequests();

    @Key("groups")
    String groups();

    @Key("groupsHint")
    String groupsHint();

    @Key("colGroupName")
    String colGroupName();

    @Key("colGroupSid")
    String colGroupSid();

    @Key("colSshAccess")
    String colSshAccess();

    @Key("colUiAccess")
    String colUiAccess();

    @Key("noGroups")
    String noGroups();

    @Key("importFromAd")
    String importFromAd();

    @Key("removeGroup")
    String removeGroup();

    @Key("removeGroupConfirm")
    String removeGroupConfirm(String name);

    @Key("groupRemoved")
    String groupRemoved();

    @Key("groupUpdated")
    String groupUpdated();

    @Key("importTitle")
    String importTitle();

    @Key("importButton")
    String importButton();

    @Key("importLoading")
    String importLoading();

    @Key("importNone")
    String importNone();

    @Key("importDomainFallback")
    String importDomainFallback();

    @Key("alreadyImported")
    String alreadyImported();

    @Key("groupsImported")
    String groupsImported(int count);
}
