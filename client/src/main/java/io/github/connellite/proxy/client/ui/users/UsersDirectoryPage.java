package io.github.connellite.proxy.client.ui.users;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.PasswordTextBox;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.UsersMessages;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAuthModeGWT;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.EnumListBox;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;
import io.github.connellite.proxy.client.util.picker.FilePickerDialog;

import java.util.List;

/**
 * Directory tab: SSH sign-in mode, Kerberos keytab, LDAP connection and search settings,
 * and the AD groups imported for access control.
 */
public class UsersDirectoryPage extends Composite {

    private final AppShell shell;
    private final UsersMessages text = AppMessages.USERS;

    private final EnumListBox<SshAuthModeGWT> mode = new EnumListBox<>(SshAuthModeGWT.values(),
            new EnumListBox.Labels<SshAuthModeGWT>() {
                @Override
                public String label(SshAuthModeGWT value) {
                    return AppMessages.sshAuthMode(value);
                }
            });

    private final TextBox keytabPath = new TextBox();
    private final TextBox servicePrincipal = new TextBox();
    private final TextBox realm = new TextBox();

    private final TextBox ldapUrl = new TextBox();
    private final TextBox baseDn = new TextBox();
    private final CheckBox anonymous = Forms.checkbox(text.ldapAnonymous());
    private final TextBox bindDn = new TextBox();
    private final PasswordTextBox bindPassword = new PasswordTextBox();
    private final FlowPanel bindPasswordField = new FlowPanel();
    private final CheckBox startTls = Forms.checkbox(text.ldapStartTls());

    private final TextBox groupFilter = new TextBox();
    private final TextBox userGroupsFilter = new TextBox();
    private final TextBox groupByNameFilter = new TextBox();
    private final TextBox userFilter = new TextBox();
    private final TextBox externalIdAttribute = new TextBox();
    private final CheckBox externalIdBinary = Forms.checkbox(text.ldapExternalIdBinary());
    private final TextBox usernameAttribute = new TextBox();
    private final CheckBox stripRealm = Forms.checkbox(text.ldapStripRealm());

    private final FlowPanel statusPanel = new FlowPanel();
    private final FlowPanel groupsHost = new FlowPanel();

    private boolean passwordSet;
    private String domain;

    public UsersDirectoryPage(AppShell shell) {
        this.shell = shell;

        for (TextBox box : new TextBox[] {keytabPath, servicePrincipal, realm, ldapUrl, baseDn, bindDn,
                groupFilter, userGroupsFilter, groupByNameFilter, userFilter, externalIdAttribute, usernameAttribute}) {
            box.getElement().setAttribute("spellcheck", "false");
        }
        anonymous.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                updateBindFields();
            }
        });

        FlowPanel root = new FlowPanel();

        FlowPanel modePanel = new FlowPanel();
        modePanel.setStyleName("panel form");
        modePanel.add(Forms.field(text.sshAuthMode(), mode, text.sshAuthModeHint()));
        root.add(modePanel);

        FlowPanel kerberos = new FlowPanel();
        kerberos.setStyleName("panel form");
        kerberos.add(new HTML(UiTemplates.HEADINGS.h2(text.kerberos())));
        Button browseKeytab = new Button(AppMessages.SFTP.browse());
        browseKeytab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                new FilePickerDialog(shell.getFiles(), keytabPath.getText(), new FilePickerDialog.Callback() {
                    @Override
                    public void onSelected(String path) {
                        keytabPath.setText(path);
                    }
                });
            }
        });
        FlowPanel keytabRow = new FlowPanel();
        keytabRow.setStyleName("input-browse");
        keytabRow.add(keytabPath);
        keytabRow.add(browseKeytab);
        kerberos.add(Forms.field(text.krbKeytab(), keytabRow, text.krbKeytabHint()));
        kerberos.add(Forms.twoCol(
                Forms.field(text.krbSpn(), servicePrincipal, text.krbSpnHint()),
                Forms.field(text.krbRealm(), realm, text.krbRealmHint())));
        root.add(kerberos);

        FlowPanel connection = new FlowPanel();
        connection.setStyleName("panel form");
        connection.add(new HTML(UiTemplates.HEADINGS.h2(text.ldapConnection())));
        connection.add(Forms.twoCol(
                Forms.field(text.ldapUrl(), ldapUrl, text.ldapUrlHint()),
                Forms.field(text.ldapBaseDn(), baseDn, text.ldapBaseDnHint())));
        connection.add(anonymous);
        bindPasswordField.add(Forms.field(text.ldapBindPassword(), bindPassword));
        connection.add(Forms.twoCol(
                Forms.field(text.ldapBindDn(), bindDn, text.ldapBindDnHint()),
                bindPasswordField));
        connection.add(startTls);
        root.add(connection);

        FlowPanel search = new FlowPanel();
        search.setStyleName("panel form");
        search.add(new HTML(UiTemplates.HEADINGS.h2(text.ldapSearch())));
        search.add(Forms.twoCol(
                Forms.field(text.ldapUserFilter(), userFilter, text.ldapUserFilterHint()),
                Forms.field(text.ldapUserGroupsFilter(), userGroupsFilter, text.ldapUserGroupsFilterHint())));
        search.add(Forms.twoCol(
                Forms.field(text.ldapGroupFilter(), groupFilter, text.ldapGroupFilterHint()),
                Forms.field(text.ldapGroupByNameFilter(), groupByNameFilter, text.ldapGroupByNameFilterHint())));
        search.add(Forms.twoCol(
                Forms.field(text.ldapExternalIdAttribute(), externalIdAttribute),
                Forms.field(text.ldapUsernameAttribute(), usernameAttribute, text.ldapUsernameAttributeHint())));
        search.add(externalIdBinary);
        search.add(stripRealm);

        Button save = new Button(AppMessages.COMMON.save());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                save();
            }
        });
        Button test = new Button(text.testConnection());
        test.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                test();
            }
        });
        search.add(Forms.formActions(save, test));
        statusPanel.setStyleName("directory-status");
        search.add(statusPanel);
        root.add(search);

        FlowPanel groupsPanel = new FlowPanel();
        groupsPanel.setStyleName("panel form");
        FlowPanel groupsHeader = new FlowPanel();
        groupsHeader.setStyleName("row-between");
        groupsHeader.add(new HTML(UiTemplates.HEADINGS.h2(text.groups())));
        Button importButton = new Button(text.importFromAd());
        importButton.setStyleName("primary");
        importButton.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                openImport();
            }
        });
        groupsHeader.add(importButton);
        groupsPanel.add(groupsHeader);
        Label groupsHint = new Label(text.groupsHint());
        groupsHint.setStyleName("field-hint");
        groupsPanel.add(groupsHint);
        groupsHost.setStyleName("table-wrap");
        groupsPanel.add(groupsHost);
        root.add(groupsPanel);

        initWidget(root);
    }

    /** Reloads settings, status and groups; called each time the tab is shown. */
    public void load() {
        shell.getUsers().getDirectorySettings(new AsyncCallback<DirectorySettingsGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DirectorySettingsGWTDTO dto) {
                apply(dto);
            }
        });
    }

    private void apply(DirectorySettingsGWTDTO dto) {
        mode.select(dto.getSshAuthMode());
        keytabPath.setText(nullToEmpty(dto.getKrbKeytabPath()));
        servicePrincipal.setText(nullToEmpty(dto.getKrbServicePrincipal()));
        realm.setText(nullToEmpty(dto.getKrbRealm()));
        ldapUrl.setText(nullToEmpty(dto.getLdapUrl()));
        baseDn.setText(nullToEmpty(dto.getLdapBaseDn()));
        anonymous.setValue(dto.isLdapAnonymous());
        bindDn.setText(nullToEmpty(dto.getLdapBindDn()));
        bindPassword.setText("");
        passwordSet = dto.isLdapBindPasswordSet();
        startTls.setValue(dto.isLdapStartTls());
        groupFilter.setText(nullToEmpty(dto.getLdapGroupFilter()));
        userGroupsFilter.setText(nullToEmpty(dto.getLdapUserGroupsFilter()));
        groupByNameFilter.setText(nullToEmpty(dto.getLdapGroupByNameFilter()));
        userFilter.setText(nullToEmpty(dto.getLdapUserFilter()));
        externalIdAttribute.setText(nullToEmpty(dto.getLdapExternalIdAttribute()));
        externalIdBinary.setValue(dto.isLdapExternalIdBinary());
        usernameAttribute.setText(nullToEmpty(dto.getLdapUsernameAttribute()));
        stripRealm.setValue(dto.isLdapStripRealm());
        updateBindFields();
        renderStatus(dto.getStatus());
        renderGroups(dto.getGroups());
    }

    private DirectorySettingsGWTDTO collect() {
        DirectorySettingsGWTDTO dto = new DirectorySettingsGWTDTO();
        dto.setSshAuthMode(mode.selected());
        dto.setKrbKeytabPath(keytabPath.getText().trim());
        dto.setKrbServicePrincipal(servicePrincipal.getText().trim());
        dto.setKrbRealm(realm.getText().trim());
        dto.setLdapUrl(ldapUrl.getText().trim());
        dto.setLdapBaseDn(baseDn.getText().trim());
        dto.setLdapAnonymous(Boolean.TRUE.equals(anonymous.getValue()));
        dto.setLdapBindDn(bindDn.getText().trim());
        dto.setLdapBindPassword(bindPassword.getText());
        dto.setLdapStartTls(Boolean.TRUE.equals(startTls.getValue()));
        dto.setLdapGroupFilter(groupFilter.getText().trim());
        dto.setLdapUserGroupsFilter(userGroupsFilter.getText().trim());
        dto.setLdapGroupByNameFilter(groupByNameFilter.getText().trim());
        dto.setLdapUserFilter(userFilter.getText().trim());
        dto.setLdapExternalIdAttribute(externalIdAttribute.getText().trim());
        dto.setLdapExternalIdBinary(Boolean.TRUE.equals(externalIdBinary.getValue()));
        dto.setLdapUsernameAttribute(usernameAttribute.getText().trim());
        dto.setLdapStripRealm(Boolean.TRUE.equals(stripRealm.getValue()));
        return dto;
    }

    private void save() {
        shell.getUsers().saveDirectorySettings(collect(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.directorySaved(), true);
                load();
            }
        });
    }

    private void test() {
        shell.getUsers().testDirectoryConnection(collect(), new AsyncCallback<DirectoryStatusGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DirectoryStatusGWTDTO status) {
                renderStatus(status);
            }
        });
    }

    private void updateBindFields() {
        boolean bind = !Boolean.TRUE.equals(anonymous.getValue());
        bindDn.setEnabled(bind);
        bindPassword.setEnabled(bind);
        bindPasswordField.clear();
        bindPasswordField.add(Forms.field(passwordSet ? text.ldapBindPasswordKeep() : text.ldapBindPassword(),
                bindPassword));
    }

    private void renderStatus(DirectoryStatusGWTDTO status) {
        statusPanel.clear();
        if (status == null) {
            return;
        }
        domain = status.getDomain();
        statusPanel.add(new HTML(UiTemplates.HEADINGS.h3(text.directoryStatus())));
        statusPanel.add(statusLine(status.isKeytabReadable() ? text.keytabOk()
                : text.keytabProblem(nullToEmpty(status.getKeytabMessage())), status.isKeytabReadable() ? "ok" : "bad"));
        if (!nullToEmpty(status.getLastLdapError()).isEmpty()) {
            statusPanel.add(statusLine(text.ldapLastError(nullToEmpty(status.getLastLdapErrorAt()),
                    status.getLastLdapError()), "bad"));
        }
        if (!nullToEmpty(status.getLastLdapSuccessAt()).isEmpty()) {
            statusPanel.add(statusLine(text.ldapLastSuccess(status.getLastLdapSuccessAt()), "ok"));
        } else if (nullToEmpty(status.getLastLdapError()).isEmpty()) {
            statusPanel.add(statusLine(text.ldapNoRequests(), "muted"));
        }
    }

    private static Label statusLine(String message, String style) {
        Label label = new Label(message);
        label.setStyleName(style);
        return label;
    }

    private void loadGroups() {
        shell.getUsers().getProxyGroups(new AsyncCallback<List<ProxyGroupRowGWTDTO>>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(List<ProxyGroupRowGWTDTO> result) {
                renderGroups(result);
            }
        });
    }

    private void renderGroups(List<ProxyGroupRowGWTDTO> groups) {
        groupsHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.colGroupName(), text.colGroupSid(), text.colSshAccess(), text.colUiAccess(),
                text.colActions());
        if (groups == null || groups.isEmpty()) {
            table.setText(1, 0, text.noGroups());
            table.getFlexCellFormatter().setColSpan(1, 0, 5);
            table.getCellFormatter().setStyleName(1, 0, "empty");
            groupsHost.add(table);
            return;
        }
        int row = 1;
        for (final ProxyGroupRowGWTDTO group : groups) {
            table.setText(row, 0, nullToEmpty(group.getName()));
            table.getCellFormatter().addStyleName(row, 0, "cell-ellipsis");
            table.setText(row, 1, nullToEmpty(group.getExternalName()));
            table.getCellFormatter().addStyleName(row, 1, "cell-ellipsis mono");
            final CheckBox ssh = new CheckBox();
            final CheckBox ui = new CheckBox();
            ssh.setValue(group.isSshAccess());
            ui.setValue(group.isUiAccess());
            ValueChangeHandler<Boolean> toggle = new ValueChangeHandler<Boolean>() {
                @Override
                public void onValueChange(ValueChangeEvent<Boolean> event) {
                    setAccess(group, Boolean.TRUE.equals(ssh.getValue()), Boolean.TRUE.equals(ui.getValue()));
                }
            };
            ssh.addValueChangeHandler(toggle);
            ui.addValueChangeHandler(toggle);
            table.setWidget(row, 2, ssh);
            table.setWidget(row, 3, ui);
            Button remove = new Button(text.removeGroup());
            remove.setStyleName("danger");
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    removeGroup(group);
                }
            });
            table.setWidget(row, 4, remove);
            row++;
        }
        CellCopy.install(table);
        groupsHost.add(table);
    }

    private void setAccess(ProxyGroupRowGWTDTO group, boolean sshAccess, boolean uiAccess) {
        shell.getUsers().setProxyGroupAccess(group.getId(), sshAccess, uiAccess, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
                loadGroups();
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.groupUpdated(), true);
            }
        });
    }

    private void removeGroup(ProxyGroupRowGWTDTO group) {
        if (!Window.confirm(text.removeGroupConfirm(nullToEmpty(group.getName())))) {
            return;
        }
        shell.getUsers().removeProxyGroup(group.getId(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.groupRemoved(), true);
                loadGroups();
            }
        });
    }

    private void openImport() {
        new AdGroupImportDialog(shell.getUsers(), domain, new AdGroupImportDialog.Callback() {
            @Override
            public void onImported(int count) {
                shell.showFlash(text.groupsImported(count), true);
                loadGroups();
            }
        });
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
