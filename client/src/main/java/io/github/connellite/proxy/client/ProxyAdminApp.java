package io.github.connellite.proxy.client;

import com.google.gwt.core.client.EntryPoint;
import com.google.gwt.core.client.GWT;
import com.google.gwt.dom.client.Document;
import com.google.gwt.i18n.client.LocaleInfo;
import com.google.gwt.user.client.rpc.ServiceDefTarget;
import com.google.gwt.user.client.ui.RootPanel;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.rpc.dashboard.DashboardService;
import io.github.connellite.proxy.client.rpc.decoy.DecoyService;
import io.github.connellite.proxy.client.rpc.decoy.DecoyServiceAsync;
import io.github.connellite.proxy.client.rpc.dashboard.DashboardServiceAsync;
import io.github.connellite.proxy.client.rpc.encryption.EncryptionService;
import io.github.connellite.proxy.client.rpc.encryption.EncryptionServiceAsync;
import io.github.connellite.proxy.client.rpc.files.FilesService;
import io.github.connellite.proxy.client.rpc.files.FilesServiceAsync;
import io.github.connellite.proxy.client.rpc.relay.RelayService;
import io.github.connellite.proxy.client.rpc.relay.RelayServiceAsync;
import io.github.connellite.proxy.client.rpc.requestheaders.HttpRequestHeadersService;
import io.github.connellite.proxy.client.rpc.requestheaders.HttpRequestHeadersServiceAsync;
import io.github.connellite.proxy.client.rpc.settings.SettingsService;
import io.github.connellite.proxy.client.rpc.settings.SettingsServiceAsync;
import io.github.connellite.proxy.client.rpc.sftp.SftpService;
import io.github.connellite.proxy.client.rpc.sftp.SftpServiceAsync;
import io.github.connellite.proxy.client.rpc.tunnel.TunnelService;
import io.github.connellite.proxy.client.rpc.tunnel.TunnelServiceAsync;
import io.github.connellite.proxy.client.rpc.upstream.UpstreamService;
import io.github.connellite.proxy.client.rpc.upstream.UpstreamServiceAsync;
import io.github.connellite.proxy.client.rpc.users.UsersService;
import io.github.connellite.proxy.client.rpc.users.UsersServiceAsync;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.util.SessionAwareRpcRequestBuilder;

public class ProxyAdminApp implements EntryPoint {

    @Override
    public void onModuleLoad() {
        String language = LocaleInfo.getCurrentLocale().getLocaleName().replace('_', '-');
        Document.get().getDocumentElement().setAttribute("lang", language);
        Document.get().setTitle(AppMessages.SHELL.brand());
        SessionAwareRpcRequestBuilder requests = new SessionAwareRpcRequestBuilder();
        DashboardServiceAsync dashboard = GWT.create(DashboardService.class);
        UsersServiceAsync users = GWT.create(UsersService.class);
        SettingsServiceAsync settings = GWT.create(SettingsService.class);
        UpstreamServiceAsync upstream = GWT.create(UpstreamService.class);
        HttpRequestHeadersServiceAsync requestHeaders = GWT.create(HttpRequestHeadersService.class);
        DecoyServiceAsync decoy = GWT.create(DecoyService.class);
        EncryptionServiceAsync encryption = GWT.create(EncryptionService.class);
        SftpServiceAsync sftp = GWT.create(SftpService.class);
        RelayServiceAsync relay = GWT.create(RelayService.class);
        TunnelServiceAsync tunnel = GWT.create(TunnelService.class);
        FilesServiceAsync files = GWT.create(FilesService.class);
        ((ServiceDefTarget) dashboard).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) users).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) settings).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) upstream).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) requestHeaders).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) decoy).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) encryption).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) sftp).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) relay).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) tunnel).setRpcRequestBuilder(requests);
        ((ServiceDefTarget) files).setRpcRequestBuilder(requests);
        AppShell shell = new AppShell(dashboard, users, settings, upstream, requestHeaders, decoy, encryption, sftp, relay, tunnel, files);
        RootPanel.get().add(shell);
        shell.showDashboard();
    }
}
