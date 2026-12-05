package io.github.connellite.proxy.client.rpc.files;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;

public interface FilesServiceAsync {

    void listServerDirectories(String path, AsyncCallback<DirectoryListingGWTDTO> callback);

    void createServerDirectory(String parentPath, String name, AsyncCallback<String> callback);
}
