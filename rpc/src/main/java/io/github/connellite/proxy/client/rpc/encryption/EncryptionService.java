package io.github.connellite.proxy.client.rpc.encryption;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;

@RemoteServiceRelativePath("rpc/encryption")
public interface EncryptionService extends RemoteService {

    EncryptionGWTDTO getEncryption();

    TlsStatusGWTDTO previewEncryption(EncryptionGWTDTO form) throws AdminRpcException;

    void saveEncryption(EncryptionGWTDTO form) throws AdminRpcException;

    /** Drops the stored ACME account location and key; the next order registers again. */
    void resetAcmeAccount() throws AdminRpcException;
}
