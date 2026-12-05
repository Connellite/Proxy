package io.github.connellite.proxy.client.rpc.upstream;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;

public interface UpstreamServiceAsync {

    void getUpstreamProxies(AsyncCallback<UpstreamProxiesPageGWTDTO> callback);

    void getUpstreamProxyForm(Long id, AsyncCallback<UpstreamProxyFormGWTDTO> callback);

    void createUpstreamProxy(UpstreamProxyFormGWTDTO form, AsyncCallback<Void> callback);

    void updateUpstreamProxy(UpstreamProxyFormGWTDTO form, AsyncCallback<Void> callback);

    void deleteUpstreamProxy(long id, AsyncCallback<Void> callback);

    void selectUpstreamProxy(long id, AsyncCallback<Void> callback);

    void clearUpstreamProxySelection(AsyncCallback<Void> callback);

    void saveOutboundSettings(OutboundSettingsGWTDTO form, AsyncCallback<Void> callback);
}
