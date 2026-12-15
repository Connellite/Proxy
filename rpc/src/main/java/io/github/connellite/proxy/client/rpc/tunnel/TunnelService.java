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

    void saveClient(boolean enabled, String server, String token, String fingerprint) throws AdminRpcException;

    void saveClipboard(boolean enabled) throws AdminRpcException;

    void saveForward(String label, String listenHost, int listenPort, String targetHost, int targetPort)
            throws AdminRpcException;

    void deleteForward(long id) throws AdminRpcException;

    void saveDialAllow(String cidr) throws AdminRpcException;

    void deleteDialAllow(long id) throws AdminRpcException;

    void changeStationPassword(String password) throws AdminRpcException;

    void savePeer(String uuid, String password, boolean autoConnect) throws AdminRpcException;

    void setPeerAuto(String uuid, boolean autoConnect) throws AdminRpcException;

    void deletePeer(long id) throws AdminRpcException;

    void connectPeer(String uuid) throws AdminRpcException;

    void disconnectPeer() throws AdminRpcException;
}
