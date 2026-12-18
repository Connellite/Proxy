package io.github.connellite.proxy.client.ui.sftp;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.safehtml.client.SafeHtmlTemplates;
import com.google.gwt.safehtml.shared.SafeHtml;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.SftpMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.rpc.dto.SftpGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpUserRowGWTDTO;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;
import io.github.connellite.proxy.client.util.picker.DirectoryPickerDialog;

/** Personal and inherited SFTP root folders and access modes. */
public class SftpPage extends Composite {

    private final AppShell shell;
    private final Label notice = new Label();
    private final FlowPanel tableHost = new FlowPanel();
    private static final Templates TEMPLATES = GWT.create(Templates.class);

    interface Templates extends SafeHtmlTemplates {
        @Template("<span>{0}</span> <span class=\"badge muted\">{1}</span>")
        SafeHtml off(String userId, String status);

        @Template("<span>{0}</span> <span class=\"badge warn\">{1}</span>")
        SafeHtml inactive(String userId, String status);

        @Template("<span>{0}</span> <span class=\"badge\">{1}</span>")
        SafeHtml readOnly(String userId, String status);

        @Template("<span>{0}</span> <span class=\"badge ok\">{1}</span>")
        SafeHtml readWrite(String userId, String status);
    }

    public SftpPage(AppShell shell) {
        this.shell = shell;

        FlowPanel root = new FlowPanel();
        SftpMessages text = AppMessages.SFTP;
        root.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        Label hint = new Label(text.hint());
        hint.setStyleName("hint sftp-hint");
        root.add(hint);

        notice.setStyleName("flash warn");
        notice.setVisible(false);
        root.add(notice);

        root.add(tableHost);

        initWidget(root);
        load();
    }

    private void load() {
        shell.getSftp().getSftpAccess(new AsyncCallback<>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(SftpPageGWTDTO result) {
                render(result);
            }
        });
    }

    private void render(SftpPageGWTDTO page) {
        boolean editable = page.isSshEnabled();
        SftpMessages text = AppMessages.SFTP;
        if (!page.isSshEnabled()) {
            notice.setText(text.sshDisabled());
            notice.setVisible(true);
        } else if (!page.isSshRunning()) {
            notice.setText(text.sshNotRunning());
            notice.setVisible(true);
        } else {
            notice.setText("");
            notice.setVisible(false);
        }

        tableHost.clear();
        FlexTable groups = new FlexTable();
        groups.setStyleName("users-table sftp-table sftp-group-table");
        Tables.header(groups, text.colGroup(), text.colFolder(), text.colAccess(),
                text.priority(), text.colActions());
        int row = 1;
        for (SftpGroupRowGWTDTO group : page.getGroups()) {
            addRow(groups, row++, group.getName(), group.getRoot(), group.isReadOnly(),
                    group.isSshAccess(), editable && group.isSshAccess(), false, group);
        }
        showTable(text.groups(), text.priorityHint(), groups, 5, text.noGroups());

        FlexTable users = new FlexTable();
        users.setStyleName("users-table sftp-table");
        Tables.header(users, new String[]{text.colUser(), text.colFolder(), text.colAccess(), text.colActions()});
        row = 1;
        for (SftpUserRowGWTDTO user : page.getUsers()) {
            addRow(users, row++, user.getUserId(), user.getRoot(), user.isReadOnly(),
                    user.isUsable(), editable, user.isDomainAccount(), null);
        }
        showTable(text.users(), null, users, 4, text.noUsers());
    }

    private void showTable(String title, String description, FlexTable table, int columns, String empty) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(title)));
        if (description != null) {
            Label hint = new Label(description);
            hint.setStyleName("field-hint");
            panel.add(hint);
        }

        if (table.getRowCount() == 1) {
            table.setText(1, 0, empty);
            table.getFlexCellFormatter().setColSpan(1, 0, columns);
            table.getCellFormatter().setStyleName(1, 0, "empty");
        }
        CellCopy.install(table);
        FlowPanel wrap = new FlowPanel();
        wrap.setStyleName("table-wrap");
        wrap.add(table);
        panel.add(wrap);
        tableHost.add(panel);
    }

    private void addRow(FlexTable table, int row, String name, String root, boolean restricted,
                        boolean usable, boolean editable, boolean domain, SftpGroupRowGWTDTO group) {
        SftpMessages text = AppMessages.SFTP;
        SafeHtml status;
        if (group != null && !usable) {
            status = TEMPLATES.inactive(name, text.groupInactive());
        } else if (root == null) {
            status = TEMPLATES.off(name, domain ? text.inherited() : text.off());
        } else if (!usable) {
            status = TEMPLATES.inactive(name, text.userInactive());
        } else {
            status = restricted ? TEMPLATES.readOnly(name, text.readOnly()) : TEMPLATES.readWrite(name, text.readWrite());
        }
        table.setHTML(row, 0, status);

        TextBox folder = new TextBox();
        folder.setText(root == null ? "" : root);
        folder.getElement().setAttribute("placeholder", group != null ? text.groupPlaceholder()
                : domain ? text.inherited() : text.folderPlaceholder());
        folder.getElement().setAttribute("maxlength", "1024");
        folder.setWidth("100%");
        folder.setEnabled(editable);
        table.setWidget(row, 1, folder);

        CheckBox readOnly = new CheckBox(text.readOnly());
        readOnly.setValue(restricted);
        readOnly.setTitle(text.readOnlyTitle());
        readOnly.setEnabled(editable);
        table.setWidget(row, 2, readOnly);

        TextBox priority = group == null ? null : new TextBox();
        if (group != null) {
            priority.setText(Integer.toString(group.getPriority()));
            priority.setWidth("100%");
            priority.setTitle(text.priorityHint());
            priority.setEnabled(editable);
            table.setWidget(row, 3, priority);
        }

        Runnable remove = () -> {
            if (group != null) {
                if (Window.confirm(text.groupConfirm(name))) {
                    shell.getSftp().removeGroupSftpAccess(group.getGroupId(), refreshed(text.groupRemoved(name)));
                }
            } else if (Window.confirm(domain ? text.inheritConfirm(name) : text.turnOffConfirm(name))) {
                shell.getSftp().removeSftpAccess(name, refreshed(domain ? text.inheritSaved(name) : text.turnedOff(name)));
            }
        };
        Runnable submit = () -> {
            String path = folder.getText().trim();
            if (path.isEmpty()) {
                if (root != null) {
                    remove.run();
                }
                return;
            }
            boolean ro = readOnly.getValue();
            AsyncCallback<Void> callback = refreshed(ro ? text.savedReadOnly(name) : text.savedReadWrite(name));
            if (group == null) {
                shell.getSftp().saveSftpAccess(name, path, ro, callback);
            } else {
                try {
                    int value = Integer.parseInt(priority.getText().trim());
                    shell.getSftp().saveGroupSftpAccess(group.getGroupId(), path, ro, value, callback);
                } catch (NumberFormatException ex) {
                    Window.alert(text.invalidPriority());
                    priority.setFocus(true);
                }
            }
        };
        folder.addKeyDownHandler(event -> {
            if (event.getNativeKeyCode() == KeyCodes.KEY_ENTER) {
                submit.run();
            }
        });

        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button browse = new Button(text.browse());
        browse.addClickHandler(event -> new DirectoryPickerDialog(shell.getFiles(), folder.getText(), folder::setText));
        Button save = new Button(AppMessages.COMMON.save());
        save.setStyleName("primary");
        save.addClickHandler(event -> submit.run());
        Button clear = new Button(domain || group != null ? text.removeFolder() : text.disable());
        clear.setStyleName("danger");
        clear.addClickHandler(event -> remove.run());
        browse.setEnabled(editable);
        save.setEnabled(editable);
        clear.setEnabled(editable && root != null);
        actions.add(browse);
        actions.add(save);
        actions.add(clear);
        table.setWidget(row, group == null ? 3 : 4, actions);
    }

    private AsyncCallback<Void> refreshed(String message) {
        return new AsyncCallback<>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(message, true);
                load();
            }
        };
    }
}
