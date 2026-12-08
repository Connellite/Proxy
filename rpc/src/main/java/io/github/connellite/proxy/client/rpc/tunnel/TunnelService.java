package io.github.connellite.proxy.client.rpc.tunnel;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;

@RemoteServiceRelativePath("rpc/tunnel")
public interface TunnelService extends RemoteService {

    TunnelPageGWTDTO getTunnelPage();

    void saveRelay(boolean enabled, String bindHost, int port) throws AdminRpcException;

    void addToken(String description) throws AdminRpcException;

    void deleteToken(long id) throws AdminRpcException;

    void saveAllow(String cidr) throws AdminRpcException;

    void deleteAllow(long id) throws AdminRpcException;

    void saveClient(boolean enabled, String server, String token, String fingerprint,
                    String listenHost, int listenPort, String sshdHost, int sshdPort) throws AdminRpcException;

    void savePeer(String uuid, boolean autoConnect) throws AdminRpcException;

    void deletePeer(long id) throws AdminRpcException;

    void connectPeer(String uuid) throws AdminRpcException;

    void disconnectPeer() throws AdminRpcException;
}
