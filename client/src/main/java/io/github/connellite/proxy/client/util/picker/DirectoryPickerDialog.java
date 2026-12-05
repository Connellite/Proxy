package io.github.connellite.proxy.client.util.picker;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.TreeItem;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.CommonMessages;
import io.github.connellite.proxy.client.rpc.files.FilesServiceAsync;
import io.github.connellite.proxy.client.util.Rpc;

/**
 * Modal folder tree over the server's file system. Folders load lazily on expand; the dialog opens
 * expanded to {@code initialPath} when it exists. The chosen absolute path goes to
 * {@link Callback#onSelected(String)}.
 */
public class DirectoryPickerDialog extends ServerFsTree {

    public DirectoryPickerDialog(FilesServiceAsync rpc, String initialPath, Callback callback) {
        super(AppMessages.COMMON.chooseFolder(), rpc, initialPath, callback);
    }

    @Override
    protected void addActions() {
        CommonMessages text = AppMessages.COMMON;

        // Icons are CSS masks over static/icons/*.svg (see app.css), so their colour stays in CSS.
        Anchor newFolder = new Anchor(text.newFolder(), "#");
        newFolder.setStyleName("dir-picker-new");
        newFolder.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                createFolder();
            }
        });
        addToBody(newFolder);
    }

    @Override
    protected boolean canConfirm(TreeItem item) {
        return item instanceof FolderItem;
    }

    private void createFolder() {
        if (!(tree.getSelectedItem() instanceof FolderItem)) {
            Window.alert(AppMessages.COMMON.selectFolderFirst());
            return;
        }
        final FolderItem parent = (FolderItem) tree.getSelectedItem();
        String name = Window.prompt(AppMessages.COMMON.newFolderPrompt(parent.path), "");
        if (name == null || name.trim().isEmpty()) {
            return;
        }
        rpc.createServerDirectory(parent.path, name.trim(), new AsyncCallback<String>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(final String created) {
                parent.reload(new Runnable() {
                    @Override
                    public void run() {
                        for (PathItem child : parent.children()) {
                            if (samePath(child.path, created)) {
                                select(child);
                                scrollIntoView(child);
                                return;
                            }
                        }
                    }
                });
            }
        });
    }
}
