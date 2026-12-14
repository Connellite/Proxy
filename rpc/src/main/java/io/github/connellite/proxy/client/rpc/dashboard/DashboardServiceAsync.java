package io.github.connellite.proxy.client.rpc.dashboard;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.DashboardDnsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardHostGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardProxyGWTDTO;

public interface DashboardServiceAsync {

    void getDashboardProxy(AsyncCallback<DashboardProxyGWTDTO> callback);

    void getDashboardDns(AsyncCallback<DashboardDnsGWTDTO> callback);

    void getDashboardHost(AsyncCallback<DashboardHostGWTDTO> callback);

    void saveNetworkInterface(String name, AsyncCallback<Void> callback);

    void getDashboardJvm(AsyncCallback<DashboardJvmGWTDTO> callback);

    void isNativeImage(AsyncCallback<Boolean> callback);

    void isLinux(AsyncCallback<Boolean> callback);
}
