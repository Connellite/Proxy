package io.github.connellite.proxy.client.util.picker;

import com.google.gwt.user.client.ui.TreeItem;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.rpc.files.FilesServiceAsync;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;

/**
 * Modal tree of server folders and files. Only a file fills the path box; a path typed into the box
 * is accepted as is, since the file may not be listed. The chosen absolute path goes to
 * {@link Callback#onSelected(String)}.
 */
public class FilePickerDialog extends ServerFsTree {

    public FilePickerDialog(FilesServiceAsync rpc, String initialPath, Callback callback) {
        super(AppMessages.COMMON.chooseFile(), rpc, initialPath, callback);
    }

    @Override
    protected void fill(FolderItem parent, DirectoryListingGWTDTO listing) {
        super.fill(parent, listing);
        for (String file : listing.getFiles()) {
            parent.addItem(new FileItem(file, lastSegment(file)));
        }
    }

    @Override
    protected boolean canConfirm(TreeItem item) {
        return item instanceof FileItem;
    }
}
