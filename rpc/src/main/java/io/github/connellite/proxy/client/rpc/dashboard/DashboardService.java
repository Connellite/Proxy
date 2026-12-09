package io.github.connellite.proxy.client.rpc.dashboard;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.dto.DashboardDnsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardHostGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardProxyGWTDTO;

@RemoteServiceRelativePath("rpc/dashboard")
public interface DashboardService extends RemoteService {

    DashboardProxyGWTDTO getDashboardProxy();

    DashboardDnsGWTDTO getDashboardDns();

    DashboardHostGWTDTO getDashboardHost();

    void saveNetworkInterface(String name);

    DashboardJvmGWTDTO getDashboardJvm();

    boolean isNativeImage();

    boolean isLinux();
}
