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

    void saveClient(boolean enabled, String server, String token, String fingerprint, AsyncCallback<Void> callback);

    void saveClipboard(boolean enabled, AsyncCallback<Void> callback);

    void saveForward(String label, String listenHost, int listenPort, String targetHost, int targetPort,
                     AsyncCallback<Void> callback);

    void deleteForward(long id, AsyncCallback<Void> callback);

    void saveDialAllow(String cidr, AsyncCallback<Void> callback);

    void deleteDialAllow(long id, AsyncCallback<Void> callback);

    void changeStationPassword(String password, AsyncCallback<Void> callback);

    void savePeer(String uuid, String password, boolean autoConnect, AsyncCallback<Void> callback);

    void setPeerAuto(String uuid, boolean autoConnect, AsyncCallback<Void> callback);

    void deletePeer(long id, AsyncCallback<Void> callback);

    void connectPeer(String uuid, AsyncCallback<Void> callback);

    void disconnectPeer(AsyncCallback<Void> callback);
}
