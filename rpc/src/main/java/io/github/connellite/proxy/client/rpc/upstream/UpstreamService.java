package io.github.connellite.proxy.client.rpc.upstream;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;

@RemoteServiceRelativePath("rpc/upstream")
public interface UpstreamService extends RemoteService {

    UpstreamProxiesPageGWTDTO getUpstreamProxies();

    UpstreamProxyFormGWTDTO getUpstreamProxyForm(Long id);

    void createUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException;

    void updateUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException;

    void deleteUpstreamProxy(long id);

    void selectUpstreamProxy(long id) throws AdminRpcException;

    void clearUpstreamProxySelection();

    /** Saves TTL and DPI tweaks for outbound sockets. Listeners keep running. */
    void saveOutboundSettings(OutboundSettingsGWTDTO form) throws AdminRpcException;
}
