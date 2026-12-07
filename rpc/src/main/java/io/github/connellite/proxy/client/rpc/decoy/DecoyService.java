package io.github.connellite.proxy.client.rpc.decoy;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.DecoyPageGWTDTO;

@RemoteServiceRelativePath("rpc/decoy")
public interface DecoyService extends RemoteService {

    DecoyPageGWTDTO getDecoy() throws AdminRpcException;

    void saveDecoy(boolean enabled, String title) throws AdminRpcException;

    void deleteDecoyPage(String name) throws AdminRpcException;

    void deleteDecoyImage(String name) throws AdminRpcException;

    void deleteDecoyFavicon() throws AdminRpcException;
}
