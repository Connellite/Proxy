package io.github.connellite.proxy.client.rpc.relay;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;

import java.util.List;

public interface RelayServiceAsync {

    void getRelayPage(AsyncCallback<RelayPageGWTDTO> callback);

    void saveRelaySettings(RelayPageGWTDTO form, AsyncCallback<Void> callback);

    void saveRelayRoute(RelayRouteRowGWTDTO row, AsyncCallback<Void> callback);

    void deleteRelayRoute(long id, AsyncCallback<Void> callback);

    void saveRelayDnsAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDnsAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDohAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDohAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDoh3Allow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDoh3Allow(long id, AsyncCallback<Void> callback);

    void saveRelayDotAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDotAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDoqAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDoqAllow(long id, AsyncCallback<Void> callback);

    void saveRelayTcpAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayTcpAllow(long id, AsyncCallback<Void> callback);

    void getSitesPage(AsyncCallback<SitesPageGWTDTO> callback);

    void saveSiteSettings(SitesPageGWTDTO form, AsyncCallback<Void> callback);

    void saveSite(SiteRowGWTDTO form, AsyncCallback<Void> callback);

    void deleteSite(long id, AsyncCallback<Void> callback);

    void orderSiteCertificate(long id, AsyncCallback<Void> callback);

    void getRelayQueryLog(AsyncCallback<List<RelayQueryRowGWTDTO>> callback);

    void getRelayTcpSessionLog(AsyncCallback<List<RelayTcpSessionRowGWTDTO>> callback);
}
