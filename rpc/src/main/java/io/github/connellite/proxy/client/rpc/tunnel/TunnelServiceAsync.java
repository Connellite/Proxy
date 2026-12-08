package io.github.connellite.proxy.client.rpc.tunnel;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;

public interface TunnelServiceAsync {

    void getTunnelPage(AsyncCallback<TunnelPageGWTDTO> callback);

    void saveRelay(boolean enabled, String bindHost, int port, AsyncCallback<Void> callback);

    void addToken(String description, AsyncCallback<Void> callback);

    void deleteToken(long id, AsyncCallback<Void> callback);

    void saveAllow(String cidr, AsyncCallback<Void> callback);

    void deleteAllow(long id, AsyncCallback<Void> callback);

    void saveClient(boolean enabled, String server, String token, String fingerprint,
                    String listenHost, int listenPort, String sshdHost, int sshdPort, AsyncCallback<Void> callback);

    void savePeer(String uuid, boolean autoConnect, AsyncCallback<Void> callback);

    void deletePeer(long id, AsyncCallback<Void> callback);

    void connectPeer(String uuid, AsyncCallback<Void> callback);

    void disconnectPeer(AsyncCallback<Void> callback);
}
