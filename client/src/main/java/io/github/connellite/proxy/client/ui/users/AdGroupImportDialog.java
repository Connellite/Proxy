package io.github.connellite.proxy.client.ui.users;

import com.google.gwt.dom.client.Element;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.InlineHTML;
import com.google.gwt.user.client.ui.InlineLabel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TreeItem;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.UsersMessages;
import io.github.connellite.proxy.client.rpc.users.UsersServiceAsync;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.picker.AbstractPickerDialog;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks AD groups to import: the domain is the root, its groups the only level below, each with a
 * check box. Groups are listed once with {@code listAdGroups()}; the search box filters that list.
 */
public class AdGroupImportDialog extends AbstractPickerDialog {

    public interface Callback {
        void onImported(int count);
    }

    private final UsersServiceAsync rpc;
    private final Callback callback;
    private final UsersMessages text = AppMessages.USERS;
    private final Label status = new Label();
    private final Button importButton = new Button(text.importButton());
    private final DomainItem domain;
    private final List<GroupItem> groups = new ArrayList<>();

    public AdGroupImportDialog(UsersServiceAsync rpc, String domainName, Callback callback) {
        super(AppMessages.USERS.importTitle());
        this.rpc = rpc;
        this.callback = callback;

        domain = new DomainItem(domainName == null || domainName.isEmpty() ? text.importDomainFallback() : domainName);
        tree.addItem(domain);
        status.setStyleName("dir-picker-empty");
        status.setText(text.importLoading());

        importButton.setStyleName("primary");
        importButton.setEnabled(false);
        importButton.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                importChecked();
            }
        });
        Button cancel = new Button(AppMessages.COMMON.cancel());
        cancel.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                hide();
            }
        });

        addToBody(tree);
        addToBody(status);
        addToFooter(importButton);
        addToFooter(cancel);
        load();
        center();
    }

    @Override
    protected String itemSearchText(TreeItem item) {
        if (item instanceof GroupItem) {
            return ((GroupItem) item).row.getName();
        }
        if (item instanceof DomainItem) {
            return ((DomainItem) item).name;
        }
        return null;
    }

    private void load() {
        rpc.listAdGroups(new AsyncCallback<List<ProxyGroupRowGWTDTO>>() {
            @Override
            public void onFailure(Throwable caught) {
                status.setText(AppMessages.COMMON.requestFailed());
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(List<ProxyGroupRowGWTDTO> result) {
                domain.removeItems();
                groups.clear();
                if (result != null) {
                    for (ProxyGroupRowGWTDTO row : result) {
                        GroupItem item = new GroupItem(row);
                        groups.add(item);
                        domain.addItem(item);
                    }
                }
                domain.setState(true, false);
                status.setText(text.importNone());
                status.setVisible(groups.isEmpty());
                applySearch();
                updateImportState();
            }
        });
    }

    private void updateImportState() {
        importButton.setEnabled(!checkedRows().isEmpty());
    }

    private List<ProxyGroupRowGWTDTO> checkedRows() {
        List<ProxyGroupRowGWTDTO> rows = new ArrayList<>();
        for (GroupItem item : groups) {
            if (!item.row.isImported() && Boolean.TRUE.equals(item.check.getValue())) {
                rows.add(item.row);
            }
        }
        return rows;
    }

    private void importChecked() {
        List<ProxyGroupRowGWTDTO> rows = checkedRows();
        if (rows.isEmpty()) {
            return;
        }
        importButton.setEnabled(false);
        rpc.importAdGroups(rows, new AsyncCallback<Integer>() {
            @Override
            public void onFailure(Throwable caught) {
                updateImportState();
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Integer count) {
                hide();
                callback.onImported(count == null ? 0 : count);
            }
        });
    }

    /**
     * Root row: the domain (or realm) the groups come from.
     */
    private final class DomainItem extends TreeItem {

        private final String name;

        DomainItem(String name) {
            this.name = name;
            getElement().addClassName("dir-tree-item");
            FlowPanel row = new FlowPanel();
            row.setStyleName("dir-tree-row");
            row.add(new InlineHTML("<span class=\"dir-tree-icon domain\"></span>"));
            InlineLabel label = new InlineLabel(name);
            label.setStyleName("dir-tree-name");
            row.add(label);
            setWidget(row);
        }

        @Override
        public void setState(boolean open, boolean fireEvents) {
            super.setState(open, fireEvents);
            Element elem = getElement();
            if (getState() && getChildCount() > 0) {
                elem.addClassName("expanded");
            } else {
                elem.removeClassName("expanded");
            }
        }
    }

    /**
     * One group with a check box. Groups already imported stay checked and disabled.
     */
    private final class GroupItem extends TreeItem {

        private final ProxyGroupRowGWTDTO row;
        private final CheckBox check = new CheckBox();

        GroupItem(ProxyGroupRowGWTDTO row) {
            this.row = row;
            getElement().addClassName("dir-tree-item");
            getElement().addClassName("empty");
            FlowPanel line = new FlowPanel();
            line.setStyleName("dir-tree-row");
            line.setTitle(row.getExternalName());
            check.setValue(row.isImported());
            check.setEnabled(!row.isImported());
            check.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
                @Override
                public void onValueChange(ValueChangeEvent<Boolean> event) {
                    updateImportState();
                }
            });
            line.add(check);
            line.add(new InlineHTML("<span class=\"dir-tree-icon group\"></span>"));
            InlineLabel name = new InlineLabel(row.getName());
            name.setStyleName("dir-tree-name");
            name.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    if (check.isEnabled()) {
                        check.setValue(!Boolean.TRUE.equals(check.getValue()), true);
                    }
                }
            });
            line.add(name);
            if (row.isImported()) {
                InlineLabel note = new InlineLabel(text.alreadyImported());
                note.setStyleName("dir-tree-note");
                line.add(note);
            }
            setWidget(line);
        }
    }
}
