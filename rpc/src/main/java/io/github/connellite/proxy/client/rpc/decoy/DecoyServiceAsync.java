package io.github.connellite.proxy.client.rpc.decoy;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.DecoyPageGWTDTO;

public interface DecoyServiceAsync {

    void getDecoy(AsyncCallback<DecoyPageGWTDTO> callback);

    void saveDecoy(boolean enabled, String title, AsyncCallback<Void> callback);

    void deleteDecoyPage(String name, AsyncCallback<Void> callback);

    void deleteDecoyImage(String name, AsyncCallback<Void> callback);

    void deleteDecoyFavicon(AsyncCallback<Void> callback);
}
