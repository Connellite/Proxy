package io.github.connellite.proxy.client.rpc.encryption;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;

public interface EncryptionServiceAsync {

    void getEncryption(AsyncCallback<EncryptionGWTDTO> callback);

    void previewEncryption(EncryptionGWTDTO form, AsyncCallback<TlsStatusGWTDTO> callback);

    void saveEncryption(EncryptionGWTDTO form, AsyncCallback<Void> callback);

    void resetAcmeAccount(AsyncCallback<Void> callback);
}
