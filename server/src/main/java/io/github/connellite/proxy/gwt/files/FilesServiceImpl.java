package io.github.connellite.proxy.gwt.files;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;
import io.github.connellite.proxy.client.rpc.files.FilesService;
import io.github.connellite.proxy.dto.DirectoryListing;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.util.ServerDirectoryUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FilesServiceImpl extends GwtRemoteServiceServlet implements FilesService {

    private final AdminRpcSupport rpc;

    @Override
    public DirectoryListingGWTDTO listServerDirectories(String path) throws AdminRpcException {
        try {
            DirectoryListing listing = ServerDirectoryUtils.list(path);
            DirectoryListingGWTDTO dto = new DirectoryListingGWTDTO();
            dto.setPath(listing.path());
            dto.setParent(listing.parent());
            dto.getDirectories().addAll(listing.directories());
            dto.getFiles().addAll(listing.files());
            return dto;
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to list server folders", ex);
        }
    }

    @Override
    public String createServerDirectory(String parentPath, String name) throws AdminRpcException {
        try {
            return ServerDirectoryUtils.create(parentPath, name);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to create folder", ex);
        }
    }
}
