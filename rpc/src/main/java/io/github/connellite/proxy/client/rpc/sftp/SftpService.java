package io.github.connellite.proxy.client.rpc.sftp;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;

@RemoteServiceRelativePath("rpc/sftp")
public interface SftpService extends RemoteService {

    SftpPageGWTDTO getSftpAccess();

    /** Grants or changes SFTP access. A blank {@code path} turns SFTP off for the user. */
    void saveSftpAccess(String userId, String path, boolean readOnly) throws AdminRpcException;

    void removeSftpAccess(String userId) throws AdminRpcException;
}
