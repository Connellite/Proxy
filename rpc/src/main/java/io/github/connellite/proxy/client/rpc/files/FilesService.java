package io.github.connellite.proxy.client.rpc.files;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;

@RemoteServiceRelativePath("rpc/files")
public interface FilesService extends RemoteService {

    /** {@code null} path lists file system roots. */
    DirectoryListingGWTDTO listServerDirectories(String path) throws AdminRpcException;

    /** Creates a subfolder {@code name} in {@code parentPath}; returns its absolute path. */
    String createServerDirectory(String parentPath, String name) throws AdminRpcException;
}
