package io.github.connellite.proxy.client.ui.encryption;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.safehtml.client.SafeHtmlTemplates;
import com.google.gwt.safehtml.shared.SafeHtml;
import com.google.gwt.user.client.Timer;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.EncryptionMessages;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;

public class EncryptionPage extends Composite {

    private final AppShell shell;

    private final EncryptionMessages text = AppMessages.ENCRYPTION;
    private final CheckBox httpsEnabled = Forms.checkbox(text.enableHttps());
    private final CheckBox httpsAuthRequired = Forms.checkbox(text.httpsAuth());
    private final BindHostList httpsBindHost = new BindHostList();
    private final PlainIntegerBox httpsPort = new PlainIntegerBox();
    private final TextBox serverName = new TextBox();
    private final Anchor manualTab = new Anchor(text.tabManual());
    private final Anchor acmeTab = new Anchor(text.tabAcme());
    private final Anchor selfSignedTab = new Anchor(text.tabSelfSigned());
    private final EncryptionManualPage manualPage = new EncryptionManualPage();
    private final EncryptionAcmePage acmePage = new EncryptionAcmePage();
    private final EncryptionSelfSignedPage selfSignedPage = new EncryptionSelfSignedPage(text.selfSignedHint());
    private final HTML runtime = new HTML();
    private final FlowPanel tlsPanel = new FlowPanel();
    private boolean acmeMode;
    private boolean selfSignedMode;

    private static final int ORDERING_POLL_MS = 3_000;
    private final Timer orderingPoll = new OrderingPollTimer();

    private static final Templates TEMPLATES = GWT.create(Templates.class);

    interface Templates extends SafeHtmlTemplates {
        @Template("<p class=\"muted\">{0} <code>{1}</code></p>")
        SafeHtml labeledCode(String label, String value);

        @Template("<p class=\"muted\">{0}</p>")
        SafeHtml muted(String text);

        @Template("<p class=\"muted\"><code>{0}</code></p>")
        SafeHtml name(String value);
    }

    public EncryptionPage(AppShell shell) {
        this.shell = shell;
        httpsPort.setMin(1);
        httpsPort.setMax(65535);
        serverName.getElement().setAttribute("maxlength", "255");
        serverName.getElement().setAttribute("placeholder", text.serverNamePlaceholder());

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        runtime.setStyleName("muted");
        runtime.getElement().getStyle().setProperty("margin", "0");
        header.add(runtime);
        root.add(header);

        FlowPanel listener = new FlowPanel();
        listener.setStyleName("panel form");
        listener.add(httpsEnabled);
        listener.add(Forms.twoCol(
                Forms.field(text.httpsBind(), httpsBindHost, AppMessages.COMMON.bindHint()),
                Forms.field(text.httpsPort(), httpsPort)));
        listener.add(httpsAuthRequired);
        root.add(listener);

        FlowPanel certificate = new FlowPanel();
        certificate.setStyleName("panel form");
        certificate.add(Forms.field(text.serverName(), serverName, text.serverNameHint()));

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        manualTab.setHref("#");
        acmeTab.setHref("#");
        manualTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showManual();
            }
        });
        acmeTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showAcme();
            }
        });
        selfSignedTab.setHref("#");
        selfSignedTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showSelfSigned();
            }
        });
        tabs.add(manualTab);
        tabs.add(acmeTab);
        tabs.add(selfSignedTab);
        certificate.add(tabs);
        certificate.add(manualPage);
        certificate.add(acmePage);
        certificate.add(selfSignedPage);
        acmePage.addResetAccountHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                resetAcmeAccount();
            }
        });

        tlsPanel.setStyleName("tls-status");
        tlsPanel.setVisible(false);
        certificate.add(tlsPanel);
        root.add(certificate);

        Button save = new Button(text.saveSettings());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                save();
            }
        });
        Button back = new Button(text.backToSettings());
        back.setStyleName("button");
        back.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.showSettings();
            }
        });
        root.add(Forms.formActions(save, back));
        initWidget(root);
        showManual();
        load();
    }

    private void showManual() {
        showMode(false, false);
    }

    private void showAcme() {
        showMode(true, false);
    }

    private void showSelfSigned() {
        showMode(false, true);
    }

    private void showMode(boolean acme, boolean selfSigned) {
        acmeMode = acme;
        selfSignedMode = selfSigned;
        boolean manual = !acme && !selfSigned;
        manualPage.setVisible(manual);
        acmePage.setVisible(acme);
        selfSignedPage.setVisible(selfSigned);
        manualTab.setStyleName(manual ? "dash-tab active" : "dash-tab");
        acmeTab.setStyleName(acme ? "dash-tab active" : "dash-tab");
        selfSignedTab.setStyleName(selfSigned ? "dash-tab active" : "dash-tab");
    }

    private void load() {
        shell.getEncryption().getEncryption(new AsyncCallback<EncryptionGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(EncryptionGWTDTO dto) {
                apply(dto);
            }
        });
    }

    private void apply(EncryptionGWTDTO dto) {
        httpsEnabled.setValue(dto.isHttpsEnabled());
        httpsAuthRequired.setValue(dto.isHttpsAuthRequired());
        httpsBindHost.fill(dto.getBindHostOptions(), dto.getHttpsBindHost());
        httpsPort.setIntValue(dto.getHttpsPort());
        serverName.setText(nullToEmpty(dto.getServerName()));
        manualPage.apply(dto);
        acmePage.apply(dto);
        selfSignedPage.apply(dto);
        if (dto.isAcmeEnabled()) {
            showAcme();
        } else if (dto.isSelfSignedEnabled()) {
            showSelfSigned();
        } else {
            showManual();
        }
        runtime.setText(text.httpsRuntime(dto.isHttpsRunning()
                ? AppMessages.COMMON.running() : AppMessages.COMMON.stopped()));
        if (dto.getLastError() != null && !dto.getLastError().isEmpty()) {
            shell.showFlash(dto.getLastError(), false);
        }
        renderTls(dto.getTlsStatus());
        scheduleOrderingPoll(dto.isAcmeOrdering());
    }

    private void scheduleOrderingPoll(boolean ordering) {
        orderingPoll.cancel();
        if (ordering) {
            orderingPoll.schedule(ORDERING_POLL_MS);
        }
    }

    private void pollOrdering() {
        if (!isAttached()) {
            return;
        }
        shell.getEncryption().getEncryption(new AsyncCallback<EncryptionGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                scheduleOrderingPoll(true);
            }

            @Override
            public void onSuccess(EncryptionGWTDTO dto) {
                acmePage.setOrdering(dto.isAcmeOrdering());
                runtime.setText(text.httpsRuntime(dto.isHttpsRunning()
                        ? AppMessages.COMMON.running() : AppMessages.COMMON.stopped()));
                renderTls(dto.getTlsStatus());
                if (!dto.isAcmeOrdering()) {
                    manualPage.apply(dto);
                }
                scheduleOrderingPoll(dto.isAcmeOrdering());
            }
        });
    }

    @Override
    protected void onUnload() {
        orderingPoll.cancel();
        super.onUnload();
    }

    private void save() {
        EncryptionGWTDTO dto = collect();
        shell.getEncryption().saveEncryption(dto, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.saved(), true);
                load();
            }
        });
    }

    private void resetAcmeAccount() {
        if (!Window.confirm(text.acmeResetAccountConfirm())) {
            return;
        }
        shell.getEncryption().resetAcmeAccount(new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.acmeAccountReset(), true);
                load();
            }
        });
    }

    private EncryptionGWTDTO collect() {
        EncryptionGWTDTO dto = new EncryptionGWTDTO();
        dto.setHttpsEnabled(httpsEnabled.getValue());
        dto.setHttpsAuthRequired(httpsAuthRequired.getValue());
        dto.setHttpsBindHost(httpsBindHost.selected());
        Integer port = httpsPort.getIntValue();
        dto.setHttpsPort(port == null ? 0 : port);
        dto.setServerName(serverName.getText().trim());
        dto.setAcmeEnabled(acmeMode);
        dto.setSelfSignedEnabled(selfSignedMode);
        manualPage.write(dto);
        acmePage.write(dto);
        selfSignedPage.write(dto);
        return dto;
    }

    private void renderTls(TlsStatusGWTDTO tls) {
        tlsPanel.clear();
        if (tls == null || !(tls.isValidCert() || tls.isValidKey()
                || (tls.getWarningValidation() != null && !tls.getWarningValidation().isEmpty()))) {
            tlsPanel.setVisible(false);
            return;
        }
        tlsPanel.setVisible(true);
        tlsPanel.add(new HTML(UiTemplates.HEADINGS.h3(text.certificateStatus())));

        FlowPanel flags = new FlowPanel();
        flags.setStyleName("tls-flags");
        String valid = text.valid();
        String invalid = text.invalid();
        flags.add(flag(text.certificateFlag(tls.isValidCert() ? valid : invalid), tls.isValidCert()));
        String keyState = tls.isValidKey() ? valid : invalid;
        String keyLabel = tls.getKeyType() != null && !tls.getKeyType().isEmpty()
                ? text.privateKeyFlagTyped(keyState, tls.getKeyType())
                : text.privateKeyFlag(keyState);
        flags.add(flag(keyLabel, tls.isValidKey()));
        flags.add(flag(text.pairFlag(tls.isValidPair() ? valid : invalid), tls.isValidPair()));
        flags.add(flag(text.chainFlag(tls.isValidChain() ? valid : invalid),
                tls.isValidChain(), !tls.isValidChain()));
        tlsPanel.add(flags);

        if (tls.getSubject() != null && !tls.getSubject().isEmpty()) {
            tlsPanel.add(new HTML(TEMPLATES.labeledCode(text.subject(), tls.getSubject())));
        }
        if (tls.getIssuer() != null && !tls.getIssuer().isEmpty()) {
            tlsPanel.add(new HTML(TEMPLATES.labeledCode(text.issuer(), tls.getIssuer())));
        }
        if (tls.getNotBefore() != null && tls.getNotAfter() != null) {
            tlsPanel.add(new HTML(TEMPLATES.muted(text.validity(tls.getNotBefore(), tls.getNotAfter()))));
        }
        if (tls.getDnsNames() != null && !tls.getDnsNames().isEmpty()) {
            tlsPanel.add(new Label(text.names()));
            for (String dnsName : tls.getDnsNames()) {
                tlsPanel.add(new HTML(TEMPLATES.name(dnsName)));
            }
        }
        if (tls.getWarningValidation() != null && !tls.getWarningValidation().isEmpty()) {
            Label warn = new Label(tls.getWarningValidation());
            warn.setStyleName("flash warn");
            tlsPanel.add(warn);
        }
    }

    private static Label flag(String text, boolean ok) {
        return flag(text, ok, false);
    }

    private static Label flag(String text, boolean ok, boolean warn) {
        Label label = new Label(text);
        label.setStyleName(ok ? "ok" : (warn ? "warn" : "bad"));
        return label;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private class OrderingPollTimer extends Timer {
        @Override
        public void run() {
            pollOrdering();
        }
    }
}
