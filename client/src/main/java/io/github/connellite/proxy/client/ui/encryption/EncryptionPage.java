package io.github.connellite.proxy.client.ui.encryption;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.safehtml.client.SafeHtmlTemplates;
import com.google.gwt.safehtml.shared.SafeHtml;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextArea;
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
    private final FlowPanel manualPanel = new FlowPanel();
    private final FlowPanel acmePanel = new FlowPanel();
    private final TextArea certificateChain = new TextArea();
    private final TextBox certificatePath = new TextBox();
    private final TextArea privateKey = new TextArea();
    private final TextBox privateKeyPath = new TextBox();
    private final TextBox acmeDirectoryUrl = new TextBox();
    private final TextBox acmeContactEmail = new TextBox();
    private final CheckBox acmeTerms = Forms.checkbox(text.acmeTerms());
    private final BindHostList acmeHttpBindHost = new BindHostList();
    private final PlainIntegerBox acmeRenewWithinDays = new PlainIntegerBox();
    private final Label acmeOrdering = new Label(text.acmeOrdering());
    private final Label keyHint = new Label();
    private final HTML runtime = new HTML();
    private final FlowPanel tlsPanel = new FlowPanel();
    private boolean privateKeySaved;
    private boolean acmeMode;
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
        certificatePath.getElement().setAttribute("maxlength", "1024");
        certificatePath.getElement().setAttribute("placeholder", text.certificatePathPlaceholder());
        privateKeyPath.getElement().setAttribute("maxlength", "1024");
        privateKeyPath.getElement().setAttribute("placeholder", text.privateKeyPathPlaceholder());
        certificateChain.setVisibleLines(10);
        certificateChain.getElement().setAttribute("placeholder", text.certificatePlaceholder());
        privateKey.setVisibleLines(8);
        acmeDirectoryUrl.getElement().setAttribute("maxlength", "1024");
        acmeDirectoryUrl.getElement().setAttribute("placeholder", text.acmeDirectoryUrlPlaceholder());
        acmeContactEmail.getElement().setAttribute("maxlength", "254");
        acmeRenewWithinDays.setMin(1);
        acmeRenewWithinDays.setMax(60);
        acmeOrdering.setStyleName("field-hint");
        acmeOrdering.setVisible(false);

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
        tabs.add(manualTab);
        tabs.add(acmeTab);
        certificate.add(tabs);

        manualPanel.add(Forms.field(text.certificates(), certificateChain, text.certificatesHint()));
        manualPanel.add(Forms.field(text.certificatePath(), certificatePath, text.certificatePathHint()));
        manualPanel.add(Forms.field(text.privateKey(), privateKey, text.privateKeyHint()));
        keyHint.setStyleName("field-hint");
        keyHint.setVisible(false);
        manualPanel.add(keyHint);
        manualPanel.add(Forms.field(text.privateKeyPath(), privateKeyPath, text.privateKeyPathHint()));
        certificate.add(manualPanel);

        acmePanel.add(Forms.field(text.acmeDirectoryUrl(), acmeDirectoryUrl, text.acmeDirectoryUrlHint()));
        acmePanel.add(Forms.field(text.acmeContactEmail(), acmeContactEmail, text.acmeContactEmailHint()));
        acmePanel.add(acmeTerms);
        acmePanel.add(Forms.field(text.acmeHttpBind(), acmeHttpBindHost, text.acmeHttpBindHint()));
        acmePanel.add(Forms.field(text.acmeRenewWithinDays(), acmeRenewWithinDays, text.acmeRenewWithinDaysHint()));
        acmePanel.add(acmeOrdering);
        certificate.add(acmePanel);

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
        acmeMode = false;
        manualPanel.setVisible(true);
        acmePanel.setVisible(false);
        manualTab.setStyleName("dash-tab active");
        acmeTab.setStyleName("dash-tab");
    }

    private void showAcme() {
        acmeMode = true;
        manualPanel.setVisible(false);
        acmePanel.setVisible(true);
        manualTab.setStyleName("dash-tab");
        acmeTab.setStyleName("dash-tab active");
    }

    private void load() {
        shell.getRpc().getEncryption(new AsyncCallback<EncryptionGWTDTO>() {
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
        privateKeySaved = dto.isPrivateKeySaved();
        httpsEnabled.setValue(dto.isHttpsEnabled());
        httpsAuthRequired.setValue(dto.isHttpsAuthRequired());
        httpsBindHost.fill(dto.getBindHostOptions(), dto.getHttpsBindHost());
        httpsPort.setIntValue(dto.getHttpsPort());
        serverName.setText(nullToEmpty(dto.getServerName()));
        certificateChain.setText(nullToEmpty(dto.getCertificateChain()));
        certificatePath.setText(nullToEmpty(dto.getCertificatePath()));
        privateKey.setText("");
        privateKey.setFocus(false);
        privateKey.getElement().setAttribute("placeholder", privateKeySaved
                ? text.privateKeySavedPlaceholder()
                : text.privateKeyEmptyPlaceholder());
        privateKeyPath.setText(nullToEmpty(dto.getPrivateKeyPath()));
        acmeDirectoryUrl.setText(nullToEmpty(dto.getAcmeDirectoryUrl()));
        acmeContactEmail.setText(nullToEmpty(dto.getAcmeContactEmail()));
        acmeTerms.setValue(dto.isAcmeTermsAccepted());
        acmeHttpBindHost.fill(dto.getBindHostOptions(), dto.getAcmeHttpBindHost());
        acmeRenewWithinDays.setIntValue(dto.getAcmeRenewWithinDays() > 0 ? dto.getAcmeRenewWithinDays() : 30);
        acmeOrdering.setVisible(dto.isAcmeOrdering());
        if (dto.isAcmeEnabled()) {
            showAcme();
        } else {
            showManual();
        }
        runtime.setText(text.httpsRuntime(dto.isHttpsRunning()
                ? AppMessages.COMMON.running() : AppMessages.COMMON.stopped()));
        keyHint.setText(privateKeySaved ? text.privateKeySavedHint() : "");
        keyHint.setVisible(privateKeySaved);
        if (dto.getLastError() != null && !dto.getLastError().isEmpty()) {
            shell.showFlash(dto.getLastError(), false);
        }
        renderTls(dto.getTlsStatus());
    }

    private void save() {
        EncryptionGWTDTO dto = collect();
        shell.getRpc().saveEncryption(dto, new AsyncCallback<Void>() {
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

    private EncryptionGWTDTO collect() {
        EncryptionGWTDTO dto = new EncryptionGWTDTO();
        dto.setHttpsEnabled(httpsEnabled.getValue());
        dto.setHttpsAuthRequired(httpsAuthRequired.getValue());
        dto.setHttpsBindHost(httpsBindHost.selected());
        Integer port = httpsPort.getIntValue();
        dto.setHttpsPort(port == null ? 0 : port);
        dto.setServerName(serverName.getText().trim());
        dto.setCertificateChain(certificateChain.getText());
        dto.setCertificatePath(certificatePath.getText().trim());
        dto.setPrivateKey(privateKey.getText());
        dto.setPrivateKeyPath(privateKeyPath.getText().trim());
        dto.setPrivateKeySaved(privateKeySaved);
        dto.setAcmeEnabled(acmeMode);
        dto.setAcmeDirectoryUrl(acmeDirectoryUrl.getText().trim());
        dto.setAcmeContactEmail(acmeContactEmail.getText().trim());
        dto.setAcmeTermsAccepted(acmeTerms.getValue());
        dto.setAcmeHttpBindHost(acmeHttpBindHost.selected());
        Integer renewDays = acmeRenewWithinDays.getIntValue();
        dto.setAcmeRenewWithinDays(renewDays == null ? 0 : renewDays);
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
}
