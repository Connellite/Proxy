package io.github.connellite.proxy.gwt;

import io.github.connellite.proxy.gwt.dashboard.DashboardServiceImpl;
import io.github.connellite.proxy.gwt.decoy.DecoyServiceImpl;
import io.github.connellite.proxy.gwt.encryption.EncryptionServiceImpl;
import io.github.connellite.proxy.gwt.files.FilesServiceImpl;
import io.github.connellite.proxy.gwt.relay.RelayServiceImpl;
import io.github.connellite.proxy.gwt.requestheaders.HttpRequestHeadersServiceImpl;
import io.github.connellite.proxy.gwt.settings.SettingsServiceImpl;
import io.github.connellite.proxy.gwt.sftp.SftpServiceImpl;
import io.github.connellite.proxy.gwt.tunnel.TunnelServiceImpl;
import io.github.connellite.proxy.gwt.upstream.UpstreamServiceImpl;
import io.github.connellite.proxy.gwt.users.UsersServiceImpl;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GwtRpcConfiguration {

    @Bean
    public ServletRegistrationBean<DashboardServiceImpl> dashboardRpcServlet(DashboardServiceImpl service) {
        return register(service, "dashboardRpc", "/proxyAdmin/rpc/dashboard");
    }

    @Bean
    public ServletRegistrationBean<UsersServiceImpl> usersRpcServlet(UsersServiceImpl service) {
        return register(service, "usersRpc", "/proxyAdmin/rpc/users");
    }

    @Bean
    public ServletRegistrationBean<SettingsServiceImpl> settingsRpcServlet(SettingsServiceImpl service) {
        return register(service, "settingsRpc", "/proxyAdmin/rpc/settings");
    }

    @Bean
    public ServletRegistrationBean<UpstreamServiceImpl> upstreamRpcServlet(UpstreamServiceImpl service) {
        return register(service, "upstreamRpc", "/proxyAdmin/rpc/upstream");
    }

    @Bean
    public ServletRegistrationBean<HttpRequestHeadersServiceImpl> requestHeadersRpcServlet(
            HttpRequestHeadersServiceImpl service) {
        return register(service, "requestHeadersRpc", "/proxyAdmin/rpc/requestheaders");
    }

    @Bean
    public ServletRegistrationBean<DecoyServiceImpl> decoyRpcServlet(DecoyServiceImpl service) {
        return register(service, "decoyRpc", "/proxyAdmin/rpc/decoy");
    }

    @Bean
    public ServletRegistrationBean<EncryptionServiceImpl> encryptionRpcServlet(EncryptionServiceImpl service) {
        return register(service, "encryptionRpc", "/proxyAdmin/rpc/encryption");
    }

    @Bean
    public ServletRegistrationBean<SftpServiceImpl> sftpRpcServlet(SftpServiceImpl service) {
        return register(service, "sftpRpc", "/proxyAdmin/rpc/sftp");
    }

    @Bean
    public ServletRegistrationBean<RelayServiceImpl> relayRpcServlet(RelayServiceImpl service) {
        return register(service, "relayRpc", "/proxyAdmin/rpc/relay");
    }

    @Bean
    public ServletRegistrationBean<TunnelServiceImpl> tunnelRpcServlet(TunnelServiceImpl service) {
        return register(service, "tunnelRpc", "/proxyAdmin/rpc/tunnel");
    }

    @Bean
    public ServletRegistrationBean<FilesServiceImpl> filesRpcServlet(FilesServiceImpl service) {
        return register(service, "filesRpc", "/proxyAdmin/rpc/files");
    }

    private static <T extends GwtRemoteServiceServlet> ServletRegistrationBean<T> register(
            T servlet, String name, String path) {
        ServletRegistrationBean<T> registration = new ServletRegistrationBean<>(servlet, path);
        registration.setName(name);
        registration.setLoadOnStartup(1);
        return registration;
    }
}
