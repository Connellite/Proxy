package io.github.connellite.proxy.client.rpc.relay;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;

import java.util.List;

@RemoteServiceRelativePath("rpc/relay")
public interface RelayService extends RemoteService {

    RelayPageGWTDTO getRelayPage();

    void saveRelaySettings(RelayPageGWTDTO form) throws AdminRpcException;

    void saveRelayRoute(RelayRouteRowGWTDTO row) throws AdminRpcException;

    void deleteRelayRoute(long id) throws AdminRpcException;

    void saveRelayDnsAllow(String cidr) throws AdminRpcException;

    void deleteRelayDnsAllow(long id) throws AdminRpcException;

    void saveRelayDohAllow(String cidr) throws AdminRpcException;

    void deleteRelayDohAllow(long id) throws AdminRpcException;

    void saveRelayDoh3Allow(String cidr) throws AdminRpcException;

    void deleteRelayDoh3Allow(long id) throws AdminRpcException;

    void saveRelayDotAllow(String cidr) throws AdminRpcException;

    void deleteRelayDotAllow(long id) throws AdminRpcException;

    void saveRelayDoqAllow(String cidr) throws AdminRpcException;

    void deleteRelayDoqAllow(long id) throws AdminRpcException;

    void saveRelayTcpAllow(String cidr) throws AdminRpcException;

    void deleteRelayTcpAllow(long id) throws AdminRpcException;

    SitesPageGWTDTO getSitesPage();

    /** Saves the site listener and restarts it. Reads enabled, bind host and port. */
    void saveSiteSettings(SitesPageGWTDTO form) throws AdminRpcException;

    /** Route, certificate, networks and headers in one save. An ACME site is ordered afterwards. */
    void saveSite(SiteRowGWTDTO form) throws AdminRpcException;

    void deleteSite(long id) throws AdminRpcException;

    /** Orders the site's ACME certificate now, even when the current one is still good. */
    void orderSiteCertificate(long id) throws AdminRpcException;

    List<RelayQueryRowGWTDTO> getRelayQueryLog();

    List<RelayTcpSessionRowGWTDTO> getRelayTcpSessionLog();
}
