package io.github.connellite.proxy.client.ui.settings;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.http.client.UrlBuilder;
import com.google.gwt.thirdparty.guava.common.base.Strings;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.PasswordTextBox;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.TextArea;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.SettingsMessages;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.List;

public class SettingsPage extends Composite {

    private final AppShell shell;

    private final SettingsMessages text = AppMessages.SETTINGS;
    private final CheckBox httpEnabled = Forms.checkbox(text.enableHttp());
    private final CheckBox socksEnabled = Forms.checkbox(text.enableSocks());
    private final CheckBox sshEnabled = Forms.checkbox(text.enableSsh());
    private final CheckBox httpAuthRequired = Forms.checkbox(text.httpAuth());
    private final CheckBox socksAuthRequired = Forms.checkbox(text.socksAuth());
    private final CheckBox socksUdpEnabled = Forms.checkbox(text.socksUdp());
    private final BindHostList httpBindHost = new BindHostList();
    private final BindHostList socksBindHost = new BindHostList();
    private final BindHostList sshBindHost = new BindHostList();
    private final PlainIntegerBox httpPort = new PlainIntegerBox();
    private final PlainIntegerBox socksPort = new PlainIntegerBox();
    private final PlainIntegerBox sshPort = new PlainIntegerBox();
    private final CheckBox webEnabled = Forms.checkbox(text.webEnable());
    private final CheckBox webHttpTest = Forms.checkbox(text.webHttpTest());
    private final CheckBox webCustom = Forms.checkbox(text.webCustom());
    private final CheckBox webEncrypt = Forms.checkbox(text.webEncrypt());
    private final BindHostList webBind = new BindHostList();
    private final PlainIntegerBox webPort = new PlainIntegerBox();
    private final TextBox webName = new TextBox();
    private final TextArea webChain = new TextArea();
    private final TextArea webKey = new TextArea();
    private final Label webSaved = new Label(text.webSaved());
    private final Label webStatus = new Label();
    private final Anchor webOpen = new Anchor(text.webOpen());
    private final FlowPanel webPem = new FlowPanel();
    private final TextBox allowInput = new TextBox();
    private final FlowPanel allowHost = new FlowPanel();
    private final Label adminPortHint = new Label();
    private final HTML status = new HTML();

    private final PasswordTextBox currentPassword = new PasswordTextBox();
    private final PasswordTextBox newPassword = new PasswordTextBox();
    private final PasswordTextBox confirmPassword = new PasswordTextBox();
    private final CheckBox adminUiLockoutEnabled = Forms.checkbox(text.adminUiLockoutEnabled());
    private final PlainIntegerBox adminUiLockoutAttempts = new PlainIntegerBox();
    private final PlainIntegerBox adminUiLockoutMinutes = new PlainIntegerBox();

    public SettingsPage(AppShell shell) {
        this.shell = shell;
        httpPort.setMin(1);
        httpPort.setMax(65535);
        socksPort.setMin(1);
        socksPort.setMax(65535);
        sshPort.setMin(1);
        sshPort.setMax(65535);
        newPassword.getElement().setAttribute("minlength", "4");
        confirmPassword.getElement().setAttribute("minlength", "4");
        adminUiLockoutAttempts.setMin(1);
        adminUiLockoutAttempts.setMax(20);
        adminUiLockoutMinutes.setMin(1);
        adminUiLockoutMinutes.setMax(1440);
        adminUiLockoutEnabled.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                updateLockoutFields();
            }
        });
        updateLockoutFields();

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        Button restart = new Button(text.restartListeners());
        restart.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                restartProxy();
            }
        });
        header.add(restart);
        root.add(header);

        FlowPanel statusRow = new FlowPanel();
        statusRow.setStyleName("muted");
        statusRow.getElement().getStyle().setProperty("marginBottom", "1rem");
        statusRow.add(status);
        Anchor encLink = new Anchor(text.encryptionSettings(), "#");
        encLink.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                shell.showEncryption();
            }
        });
        statusRow.add(new HTML(" · "));
        statusRow.add(encLink);
        root.add(statusRow);

        root.add(new HTML(UiTemplates.HEADINGS.h2(text.listeners())));

        FlowPanel httpPanel = new FlowPanel();
        httpPanel.setStyleName("panel form");
        httpPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.http())));
        httpPanel.add(httpEnabled);
        httpPanel.add(Forms.twoCol(
                Forms.field(text.httpBind(), httpBindHost, AppMessages.COMMON.bindHint()),
                Forms.field(text.httpPort(), httpPort)));
        httpPanel.add(httpAuthRequired);
        root.add(httpPanel);

        FlowPanel socksPanel = new FlowPanel();
        socksPanel.setStyleName("panel form");
        socksPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.socks())));
        socksPanel.add(socksEnabled);
        socksPanel.add(Forms.twoCol(
                Forms.field(text.socksBind(), socksBindHost, AppMessages.COMMON.bindHint()),
                Forms.field(text.socksPort(), socksPort)));
        socksPanel.add(socksAuthRequired);
        socksPanel.add(socksUdpEnabled);
        Label udpHint = new Label(text.socksUdpHint());
        udpHint.setStyleName("muted");
        socksPanel.add(udpHint);
        root.add(socksPanel);

        FlowPanel sshPanel = new FlowPanel();
        sshPanel.setStyleName("panel form");
        sshPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.ssh())));
        sshPanel.add(sshEnabled);
        sshPanel.add(Forms.twoCol(
                Forms.field(text.sshBind(), sshBindHost, AppMessages.COMMON.bindHint()),
                Forms.field(text.sshPort(), sshPort)));
        Label sshHint = new Label(text.sshHint());
        sshHint.setStyleName("muted");
        sshPanel.add(sshHint);
        root.add(sshPanel);

        FlowPanel web = new FlowPanel();
        web.setStyleName("panel form");
        web.add(new HTML(UiTemplates.HEADINGS.h2(text.webProxy())));
        web.add(webEnabled);
        webPort.setMin(1);
        webPort.setMax(65535);
        web.add(Forms.twoCol(Forms.field(text.webBind(), webBind, AppMessages.COMMON.bindHint()),
                Forms.field(text.webPort(), webPort)));
        web.add(Forms.field(text.webName(), webName));
        web.add(webHttpTest);
        webHttpTest.addValueChangeHandler(event -> updateWebTls());
        web.add(webCustom);
        webPem.add(Forms.twoCol(Forms.field(text.webChain(), webChain), Forms.field(text.webKey(), webKey)));
        webPem.add(webSaved);
        webPem.setVisible(false);
        webCustom.addValueChangeHandler(event -> updateWebTls());
        web.add(webPem);
        web.add(webEncrypt);
        web.add(new Label(text.webHint()));
        web.add(webStatus);
        webOpen.setTarget("_blank");
        webOpen.getElement().setAttribute("rel", "noopener noreferrer");
        webOpen.setVisible(false);
        web.add(webOpen);
        root.add(web);

        FlowPanel allowPanel = new FlowPanel();
        allowPanel.setStyleName("panel form");
        Label allowTitle = new Label(text.allowedNetworks());
        allowTitle.getElement().getStyle().setProperty("fontWeight", "600");
        allowPanel.add(allowTitle);
        Label allowHint = new Label(text.allowedNetworksHint());
        allowHint.setStyleName("field-hint");
        allowPanel.add(allowHint);
        allowInput.setWidth("100%");
        allowPanel.add(allowInput);
        Button addNetwork = new Button(AppMessages.COMMON.add());
        addNetwork.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveAllow();
            }
        });
        allowPanel.add(Forms.formActions(addNetwork));
        allowHost.setVisible(false);
        allowPanel.add(allowHost);
        root.add(allowPanel);

        Button save = new Button(text.saveRestart());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveSettings();
            }
        });
        FlowPanel saveRow = Forms.formActions(save);
        saveRow.addStyleName("settings-save");
        root.add(saveRow);

        FlowPanel passwordPanel = new FlowPanel();
        passwordPanel.setStyleName("panel form");
        passwordPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.adminPassword())));
        passwordPanel.add(Forms.field(text.currentPassword(), currentPassword));
        passwordPanel.add(Forms.field(text.newPassword(), newPassword));
        passwordPanel.add(Forms.field(text.confirmPassword(), confirmPassword));
        Button changePwd = new Button(text.changePassword());
        changePwd.setStyleName("primary");
        changePwd.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                changePassword();
            }
        });
        passwordPanel.add(Forms.formActions(changePwd));
        root.add(passwordPanel);

        FlowPanel lockoutPanel = new FlowPanel();
        lockoutPanel.setStyleName("panel form");
        lockoutPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.adminUiLockout())));
        lockoutPanel.add(adminUiLockoutEnabled);
        lockoutPanel.add(Forms.field(text.adminUiLockoutAttempts(), adminUiLockoutAttempts));
        lockoutPanel.add(Forms.field(text.adminUiLockoutMinutes(), adminUiLockoutMinutes));
        Button saveLockout = new Button(text.adminUiLockoutSave());
        saveLockout.setStyleName("primary");
        saveLockout.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveAdminUiLockout();
            }
        });
        lockoutPanel.add(Forms.formActions(saveLockout));
        root.add(lockoutPanel);

        initWidget(root);
        load();
    }

    private void renderAllows(List<RelayAllowRowGWTDTO> rows) {
        allowHost.clear();
        if (rows == null || rows.isEmpty()) {
            allowHost.setStyleName("");
            allowHost.setVisible(false);
            return;
        }
        allowHost.setStyleName("table-wrap");
        allowHost.setVisible(true);
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.network(), "");
        int row = 1;
        for (RelayAllowRowGWTDTO allow : rows) {
            table.setText(row, 0, allow.getCidr() == null ? "" : allow.getCidr());
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    deleteAllow(allow.getId());
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        allowHost.add(table);
    }

    private void saveAllow() {
        shell.getSettings().saveProxyAllow(allowInput.getText(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                allowInput.setText("");
                shell.showFlash(text.networkSaved(), true);
                load();
            }
        });
    }

    private void deleteAllow(Long id) {
        if (id == null) {
            return;
        }
        shell.getSettings().deleteProxyAllow(id, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.networkDeleted(), true);
                load();
            }
        });
    }

    private void load() {
        shell.getSettings().getSettings(new AsyncCallback<SettingsGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(SettingsGWTDTO dto) {
                httpEnabled.setValue(dto.isHttpEnabled());
                socksEnabled.setValue(dto.isSocksEnabled());
                sshEnabled.setValue(dto.isSshEnabled());
                httpAuthRequired.setValue(dto.isHttpAuthRequired());
                socksAuthRequired.setValue(dto.isSocksAuthRequired());
                socksUdpEnabled.setValue(dto.isSocksUdpEnabled());
                httpBindHost.fill(dto.getBindHostOptions(), dto.getHttpBindHost());
                socksBindHost.fill(dto.getBindHostOptions(), dto.getSocksBindHost());
                sshBindHost.fill(dto.getBindHostOptions(), dto.getSshBindHost());
                httpPort.setIntValue(dto.getHttpPort());
                socksPort.setIntValue(dto.getSocksPort());
                sshPort.setIntValue(dto.getSshPort());
                webEnabled.setValue(dto.isWebProxyEnabled());
                webBind.fill(dto.getBindHostOptions(), dto.getWebProxyBindHost());
                webPort.setIntValue(dto.getWebProxyPort());
                webName.setText(dto.getWebProxyServerName());
                webCustom.setValue(dto.isWebProxyCustomCertificate());
                webHttpTest.setValue(dto.isWebProxyHttpTestMode());
                updateWebTls();
                webChain.setText(dto.getWebProxyCertificateChain());
                webKey.setText("");
                webSaved.setVisible(dto.isWebProxyKeySaved());
                webEncrypt.setValue(dto.isWebProxyWispTlsEnabled());
                webStatus.setText(onOff(dto.isWebProxyRunning()) + " · " + dto.getWebProxyVersions());
                webOpen.setVisible(dto.isWebProxyRunning());
                if (dto.isWebProxyRunning()) {
                    String host = webName.getText();
                    host = Strings.nullToEmpty(host).trim();
                    if (host.isEmpty()) {
                        host = dto.getWebProxyBindHost();
                    }
                    if (Strings.isNullOrEmpty(host) || "0.0.0.0".equals(host) || "127.0.0.1".equals(host)) {
                        host = Window.Location.getHostName();
                    }
                    webOpen.setHref(new UrlBuilder()
                            .setProtocol(dto.isWebProxyHttpTestMode() ? "http" : "https")
                            .setHost(host)
                            .setPort(dto.getWebProxyPort())
                            .setPath("/")
                            .buildString());
                }
                adminUiLockoutEnabled.setValue(dto.isAdminUiLockoutEnabled());
                adminUiLockoutAttempts.setIntValue(dto.getAdminUiLockoutMaxAttempts());
                adminUiLockoutMinutes.setIntValue(dto.getAdminUiLockoutMinutes());
                updateLockoutFields();
                renderAllows(dto.getProxyAllows());
                adminPortHint.setText(text.adminPortHint());
                status.setText(text.listenerStatus(
                        onOff(dto.isHttpRunning()),
                        onOff(dto.isHttpsRunning()),
                        onOff(dto.isSocksRunning()),
                        onOff(dto.isSshRunning())));
                if (dto.getLastError() != null && !dto.getLastError().isEmpty()) {
                    shell.showFlash(dto.getLastError(), false);
                }
            }
        });
    }

    private void updateWebTls() {
        boolean secure = !webHttpTest.getValue();
        webCustom.setVisible(secure);
        webPem.setVisible(secure && webCustom.getValue());
        webEncrypt.setVisible(secure);
    }

    private void saveSettings() {
        shell.getSettings().saveSettings(collectSettings(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.saved(), true);
                shell.refreshNavState();
                load();
            }
        });
    }

    private void restartProxy() {
        shell.getSettings().restartProxy(new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.restarted(), true);
                load();
            }
        });
    }

    private void changePassword() {
        PasswordChangeGWTDTO dto = new PasswordChangeGWTDTO();
        dto.setCurrentPassword(currentPassword.getText());
        dto.setNewPassword(newPassword.getText());
        dto.setConfirmPassword(confirmPassword.getText());
        shell.getSettings().changePassword(dto, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                currentPassword.setText("");
                newPassword.setText("");
                confirmPassword.setText("");
                shell.showFlash(text.passwordChanged(), true);
            }
        });
    }

    private void updateLockoutFields() {
        boolean on = Boolean.TRUE.equals(adminUiLockoutEnabled.getValue());
        adminUiLockoutAttempts.setEnabled(on);
        adminUiLockoutMinutes.setEnabled(on);
    }

    private void saveAdminUiLockout() {
        Integer attempts = adminUiLockoutAttempts.getIntValue();
        Integer minutes = adminUiLockoutMinutes.getIntValue();
        shell.getSettings().saveAdminUiLockout(
                Boolean.TRUE.equals(adminUiLockoutEnabled.getValue()),
                attempts == null ? 0 : attempts,
                minutes == null ? 0 : minutes,
                new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        shell.showFlash(text.adminUiLockoutSaved(), true);
                    }
                });
    }

    private SettingsGWTDTO collectSettings() {
        SettingsGWTDTO dto = new SettingsGWTDTO();
        dto.setHttpEnabled(httpEnabled.getValue());
        dto.setSocksEnabled(socksEnabled.getValue());
        dto.setSshEnabled(sshEnabled.getValue());
        dto.setHttpAuthRequired(httpAuthRequired.getValue());
        dto.setSocksAuthRequired(socksAuthRequired.getValue());
        dto.setSocksUdpEnabled(socksUdpEnabled.getValue());
        dto.setHttpBindHost(httpBindHost.selected());
        dto.setSocksBindHost(socksBindHost.selected());
        dto.setSshBindHost(sshBindHost.selected());
        Integer hp = httpPort.getIntValue();
        Integer sp = socksPort.getIntValue();
        Integer sshp = sshPort.getIntValue();
        dto.setHttpPort(hp == null ? 0 : hp);
        dto.setSocksPort(sp == null ? 0 : sp);
        dto.setSshPort(sshp == null ? 0 : sshp);
        dto.setWebProxyEnabled(webEnabled.getValue());
        dto.setWebProxyHttpTestMode(webHttpTest.getValue());
        dto.setWebProxyBindHost(webBind.selected());
        Integer port = webPort.getIntValue();
        dto.setWebProxyPort(port == null ? 0 : port);
        dto.setWebProxyServerName(webName.getText().trim());
        dto.setWebProxyCustomCertificate(webCustom.getValue());
        dto.setWebProxyCertificateChain(webChain.getText().trim());
        dto.setWebProxyPrivateKey(webKey.getText());
        dto.setWebProxyWispTlsEnabled(webEncrypt.getValue());
        return dto;
    }

    private static String onOff(boolean running) {
        return running ? AppMessages.COMMON.running() : AppMessages.COMMON.stopped();
    }
}
