package io.github.connellite.proxy.client.util.picker;

import com.google.gwt.dom.client.Element;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.DoubleClickEvent;
import com.google.gwt.event.dom.client.DoubleClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.event.dom.client.KeyDownHandler;
import com.google.gwt.event.dom.client.KeyUpEvent;
import com.google.gwt.event.dom.client.KeyUpHandler;
import com.google.gwt.event.logical.shared.SelectionEvent;
import com.google.gwt.event.logical.shared.SelectionHandler;
import com.google.gwt.safehtml.shared.SafeHtmlBuilder;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.InlineLabel;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.TreeItem;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.rpc.files.FilesServiceAsync;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;
import io.github.connellite.proxy.client.util.Rpc;

import java.util.ArrayList;
import java.util.List;

/**
 * Modal tree over the server's file system with a path box and Select / Close buttons. Folders load
 * lazily on expand; the dialog opens expanded to {@code initialPath} when it exists. Subclasses decide
 * what each folder shows ({@link #fill}) and which items fill the path box ({@link #canConfirm}).
 */
public abstract class ServerFsTree extends AbstractPickerDialog {

    public interface Callback {
        void onSelected(String path);
    }

    protected final FilesServiceAsync rpc;
    private final Callback callback;
    private final TextBox pathBox = new TextBox();
    private final Button select = new Button(AppMessages.COMMON.select());

    protected ServerFsTree(String titleText, FilesServiceAsync rpc, String initialPath, Callback callback) {
        super(titleText);
        this.rpc = rpc;
        this.callback = callback;

        tree.addSelectionHandler(new SelectionHandler<TreeItem>() {
            @Override
            public void onSelection(SelectionEvent<TreeItem> event) {
                TreeItem item = event.getSelectedItem();
                if (item instanceof PathItem && canConfirm(item)) {
                    pathBox.setText(((PathItem) item).path);
                    updateSelectState();
                }
            }
        });
        FlowPanel pathRow = new FlowPanel();
        pathRow.setStyleName("dir-picker-path-row");
        InlineLabel pathLabel = new InlineLabel(AppMessages.COMMON.path());
        pathLabel.setStyleName("dir-picker-path-label");
        pathBox.setStyleName("dir-picker-path");
        pathBox.getElement().setAttribute("spellcheck", "false");
        pathBox.addKeyDownHandler(new KeyDownHandler() {
            @Override
            public void onKeyDown(KeyDownEvent event) {
                if (event.getNativeKeyCode() == KeyCodes.KEY_ENTER) {
                    choose();
                }
            }
        });
        pathRow.add(pathLabel);
        pathRow.add(pathBox);

        select.setStyleName("primary");
        select.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                choose();
            }
        });
        Button cancel = new Button(AppMessages.COMMON.close());
        cancel.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                hide();
            }
        });
        addToFooter(select);
        addToFooter(cancel);

        addActions();
        addToBody(tree);
        addToBody(pathRow);

        String target = initialPath == null ? "" : initialPath.trim();
        pathBox.setText(target);
        updateSelectState();
        pathBox.addKeyUpHandler(new KeyUpHandler() {
            @Override
            public void onKeyUp(KeyUpEvent event) {
                updateSelectState();
            }
        });
        loadRoots(target);
        center();
    }

    /**
     * Adds widgets above the tree. Called from the constructor of this class, before the subclass
     * constructor runs, so it must not use fields of the subclass.
     */
    protected void addActions() {
    }

    /** Adds the items of one loaded folder; by default its subfolders only. */
    protected void fill(FolderItem parent, DirectoryListingGWTDTO listing) {
        for (String dir : listing.getDirectories()) {
            parent.addItem(new FolderItem(dir, lastSegment(dir)));
        }
    }

    /** Whether selecting {@code item} puts its path into the path box. */
    protected abstract boolean canConfirm(TreeItem item);

    private void loadRoots(final String target) {
        rpc.listServerDirectories(null, new AsyncCallback<DirectoryListingGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DirectoryListingGWTDTO result) {
                tree.clear();
                List<FolderItem> roots = new ArrayList<FolderItem>();
                for (String root : result.getDirectories()) {
                    FolderItem item = new FolderItem(root, root);
                    roots.add(item);
                    tree.addItem(item);
                }
                FolderItem start = target.isEmpty() ? null : containing(roots, target);
                if (start != null) {
                    revealPath(start, target);
                } else if (roots.size() == 1) {
                    // Unix: a single "/" root, open it like a file manager would.
                    roots.get(0).expand(null);
                    select(roots.get(0));
                }
            }
        });
    }

    /**
     * Expands items from {@code item} down to {@code target}, then selects the deepest match.
     */
    private void revealPath(final PathItem item, final String target) {
        if (samePath(item.path, target) || !(item instanceof FolderItem)) {
            select(item);
            scrollIntoView(item);
            return;
        }
        FolderItem folder = (FolderItem) item;
        folder.expand(new Runnable() {
            @Override
            public void run() {
                PathItem next = containing(folder.children(), target);
                if (next == null) {
                    select(folder);
                    scrollIntoView(folder);
                } else {
                    revealPath(next, target);
                }
            }
        });
    }

    protected void select(PathItem item) {
        tree.setSelectedItem(item);
    }

    @Override
    protected String itemSearchText(TreeItem item) {
        return item instanceof PathItem ? ((PathItem) item).label : null;
    }

    private void updateSelectState() {
        select.setEnabled(!pathBox.getText().trim().isEmpty());
    }

    private void choose() {
        String path = pathBox.getText().trim();
        if (path.isEmpty()) {
            return;
        }
        hide();
        callback.onSelected(path);
    }

    private static <T extends PathItem> T containing(List<T> items, String target) {
        for (T item : items) {
            if (isSameOrAncestor(item.path, target)) {
                return item;
            }
        }
        return null;
    }

    protected static boolean isSameOrAncestor(String ancestor, String path) {
        if (samePath(ancestor, path)) {
            return true;
        }
        String prefix = ancestor.endsWith("/") || ancestor.endsWith("\\") ? ancestor : ancestor + separator(path);
        return windows(path)
                ? path.toLowerCase().startsWith(prefix.toLowerCase())
                : path.startsWith(prefix);
    }

    protected static boolean samePath(String a, String b) {
        String left = trimSeparator(a);
        String right = trimSeparator(b);
        return windows(b) ? left.equalsIgnoreCase(right) : left.equals(right);
    }

    private static String trimSeparator(String path) {
        // Keep roots ("/", "C:\") intact.
        if (path.length() > 1 && (path.endsWith("/") || path.endsWith("\\")) && !path.endsWith(":\\")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    protected static boolean windows(String path) {
        return path.indexOf('\\') >= 0 || (path.length() > 1 && path.charAt(1) == ':');
    }

    private static String separator(String path) {
        return windows(path) ? "\\" : "/";
    }

    protected static String lastSegment(String dir) {
        String path = trimSeparator(dir);
        int cut = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return cut >= 0 && cut < path.length() - 1 ? path.substring(cut + 1) : path;
    }

    /**
     * One row of the tree: toggle, icon, name. {@code iconHtml} is the icon span.
     */
    protected abstract static class PathItem extends TreeItem {

        final String path;
        final String label;

        PathItem(String path, String label, String iconHtml) {
            this.path = path;
            this.label = label;
            getElement().addClassName("dir-tree-item");
            SafeHtmlBuilder html = new SafeHtmlBuilder();
            html.appendHtmlConstant(iconHtml);
            html.appendHtmlConstant("<span class=\"dir-tree-name\">");
            html.appendEscaped(label);
            html.appendHtmlConstant("</span>");
            HTML row = new HTML(html.toSafeHtml());
            row.setStyleName("dir-tree-row");
            row.setTitle(path);
            row.addDoubleClickHandler(new DoubleClickHandler() {
                @Override
                public void onDoubleClick(DoubleClickEvent event) {
                    onDoubleClicked();
                }
            });
            setWidget(row);
        }

        abstract void onDoubleClicked();
    }

    /**
     * One folder: a row (toggle, icon, name) and lazily loaded children.
     */
    protected final class FolderItem extends PathItem {

        private boolean loaded;
        private boolean loading;

        FolderItem(String path, String label) {
            super(path, label, "<span class=\"dir-tree-icon\"></span>");
            addPlaceholder();
        }

        @Override
        void onDoubleClicked() {
            setState(!getState());
        }

        @Override
        public void setState(boolean open, boolean fireEvents) {
            if (open && !loaded) {
                load(null);
                return;
            }
            super.setState(open, fireEvents);
            updateToggle();
        }

        List<PathItem> children() {
            List<PathItem> result = new ArrayList<>();
            for (int i = 0; i < getChildCount(); i++) {
                if (getChild(i) instanceof PathItem) {
                    result.add((PathItem) getChild(i));
                }
            }
            return result;
        }

        void expand(final Runnable after) {
            if (loaded) {
                setState(true, false);
                if (after != null) {
                    after.run();
                }
                return;
            }
            load(after);
        }

        void reload(Runnable after) {
            loaded = false;
            load(after);
        }

        private void addPlaceholder() {
            TreeItem placeholder = new TreeItem();
            placeholder.setText("\u2026");
            addItem(placeholder);
        }

        private void updateToggle() {
            Element elem = getElement();
            if (getState() && getChildCount() > 0) {
                elem.addClassName("expanded");
            } else {
                elem.removeClassName("expanded");
            }
            if (loaded && getChildCount() == 0) {
                elem.addClassName("empty");
            } else {
                elem.removeClassName("empty");
            }
        }

        private void load(final Runnable after) {
            if (loading) {
                return;
            }
            loading = true;
            getElement().addClassName("loading");
            rpc.listServerDirectories(path, new AsyncCallback<DirectoryListingGWTDTO>() {
                @Override
                public void onFailure(Throwable caught) {
                    loading = false;
                    getElement().removeClassName("loading");
                    Rpc.showFailure(caught);
                }

                @Override
                public void onSuccess(DirectoryListingGWTDTO result) {
                    loading = false;
                    loaded = true;
                    getElement().removeClassName("loading");
                    removeItems();
                    fill(FolderItem.this, result);
                    setState(true, false);
                    applySearch();
                    if (after != null) {
                        after.run();
                    }
                }
            });
        }
    }

    /**
     * One file: a leaf row without a toggle. Double click confirms it.
     */
    protected final class FileItem extends PathItem {

        FileItem(String path, String label) {
            super(path, label, "<span class=\"dir-tree-icon file\"></span>");
            getElement().addClassName("empty");
        }

        @Override
        void onDoubleClicked() {
            if (canConfirm(this)) {
                pathBox.setText(path);
                choose();
            }
        }
    }
}
