package io.github.connellite.proxy.client.rpc.sftp;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;

public interface SftpServiceAsync {

    void getSftpAccess(AsyncCallback<SftpPageGWTDTO> callback);

    void saveSftpAccess(String userId, String path, boolean readOnly, AsyncCallback<Void> callback);

    void removeSftpAccess(String userId, AsyncCallback<Void> callback);
    void saveGroupSftpAccess(long groupId, String path, boolean readOnly, int priority, AsyncCallback<Void> callback);

    void removeGroupSftpAccess(long groupId, AsyncCallback<Void> callback);
}
