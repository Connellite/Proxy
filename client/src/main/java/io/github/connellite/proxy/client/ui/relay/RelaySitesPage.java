package io.github.connellite.proxy.client.ui.relay;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.event.dom.client.KeyDownHandler;
import com.google.gwt.user.client.Timer;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.HTMLTable;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.EncryptionMessages;
import io.github.connellite.proxy.client.messages.SitesMessages;
import io.github.connellite.proxy.client.rpc.dto.SiteCertificateSourceGWT;
import io.github.connellite.proxy.client.rpc.dto.SiteHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.ui.encryption.EncryptionManualPage;
import io.github.connellite.proxy.client.ui.encryption.EncryptionSelfSignedPage;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.ArrayList;
import java.util.List;

/**
 * Published sites: the listener, the form of one site with its certificate, networks and headers,
 * and the table of sites. Networks and headers are edited in the form and saved with the site.
 */
public class RelaySitesPage extends Composite {

    private static final int ORDERING_POLL_MS = 3_000;

    private final AppShell shell;
    private final SitesMessages text = AppMessages.SITES;
    private final EncryptionMessages encryption = AppMessages.ENCRYPTION;

    private final CheckBox siteEnabled = Forms.checkbox(text.enableSites());
    private final BindHostList bindHost = new BindHostList();
    private final PlainIntegerBox port = new PlainIntegerBox();
    private final Label runtime = new Label();

    private final TextBox publicName = new TextBox();
    private final TextBox upstreamHost = new TextBox();
    private final TextBox upstreamPort = new TextBox();
    private final CheckBox proxyRedirect = Forms.checkbox(text.proxyRedirect());
    private final CheckBox enabled = Forms.checkbox(AppMessages.COMMON.enabled());

    private final Anchor manualTab = new Anchor(encryption.tabManual());
    private final Anchor acmeTab = new Anchor(encryption.tabAcme());
    private final Anchor selfSignedTab = new Anchor(encryption.tabSelfSigned());
    private final EncryptionManualPage manualPage = new EncryptionManualPage();
    private final EncryptionSelfSignedPage selfSignedPage = new EncryptionSelfSignedPage(text.selfSignedHint());
    private final FlowPanel acmePanel = new FlowPanel();
    private final Label acmeTerms = new Label(text.acmeTermsMissing());
    private final Label acmeOrdering = new Label(text.acmeOrdering());
    private final Label acmeError = new Label();
    private final Button acmeOrder = new Button(text.acmeOrder());
    private final FlowPanel statusPanel = new FlowPanel();
    private SiteCertificateSourceGWT source = SiteCertificateSourceGWT.MANUAL;

    private final TextBox networkInput = new TextBox();
    private final FlowPanel networksHost = new FlowPanel();
    private final List<String> networks = new ArrayList<>();

    private final TextBox headerName = new TextBox();
    private final TextBox headerValue = new TextBox();
    private final FlowPanel headersHost = new FlowPanel();
    private final List<SiteHeaderRowGWTDTO> headers = new ArrayList<>();

    private final FlowPanel tableHost = new FlowPanel();
    private final Timer orderingPoll = new Timer() {
        @Override
        public void run() {
            if (isAttached()) {
                load(false);
            }
        }
    };

    private SitesPageGWTDTO loaded;
    private Long editingId;

    public RelaySitesPage(AppShell shell) {
        this.shell = shell;
        port.setMin(1);
        port.setMax(65535);
        upstreamPort.getElement().setAttribute("inputmode", "numeric");
        publicName.getElement().setAttribute("placeholder", "app.example.com");
        upstreamHost.getElement().setAttribute("placeholder", "app.example.internal");
        upstreamPort.getElement().setAttribute("placeholder", "80");

        FlowPanel root = new FlowPanel();
        root.add(listenerPanel());
        root.add(sitePanel());
        root.add(tablePanel());
        initWidget(root);
        clearForm();
    }

    public void refresh() {
        load(true);
    }

    @Override
    protected void onUnload() {
        orderingPoll.cancel();
        super.onUnload();
    }

    private FlowPanel listenerPanel() {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h2(text.listener())));
        runtime.setStyleName("muted");
        header.add(runtime);
        panel.add(header);
        panel.add(siteEnabled);
        panel.add(Forms.twoCol(
                Forms.field(text.sitesBind(), bindHost, AppMessages.COMMON.bindHint()),
                Forms.field(text.sitesPort(), port)));
        Label hint = new Label(text.sitesHint());
        hint.setStyleName("muted");
        panel.add(hint);
        Button save = new Button(text.saveListener());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveListener();
            }
        });
        panel.add(Forms.formActions(save));
        return panel;
    }

    private FlowPanel sitePanel() {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(text.site())));
        panel.add(Forms.field(text.publicName(), publicName, text.publicNameHint()));
        panel.add(Forms.twoCol(
                Forms.field(text.upstreamHost(), upstreamHost, text.upstreamHostHint()),
                Forms.field(text.upstreamPort(), upstreamPort, text.upstreamPortHint())));
        panel.add(enabled);
        panel.add(proxyRedirect);

        panel.add(new HTML(UiTemplates.HEADINGS.h3(text.certificate())));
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
                showSource(SiteCertificateSourceGWT.SELF_SIGNED);
            }
        });
        tabs.add(manualTab);
        tabs.add(acmeTab);
        tabs.add(selfSignedTab);
        panel.add(tabs);
        panel.add(manualPage);
        panel.add(acmePanel());
        panel.add(selfSignedPage);
        statusPanel.setStyleName("tls-status");
        panel.add(statusPanel);

        panel.add(networksEditor());
        panel.add(headersEditor());

        Button save = new Button(text.saveSite());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveSite();
            }
        });
        Button clear = new Button(text.newSite());
        clear.setStyleName("button");
        clear.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                clearForm();
                render();
            }
        });
        panel.add(Forms.formActions(save, clear));
        return panel;
    }

    private FlowPanel acmePanel() {
        Label hint = new Label(text.acmeHint());
        hint.setStyleName("field-hint");
        acmePanel.add(hint);
        acmeTerms.setStyleName("flash warn");
        acmePanel.add(acmeTerms);
        acmeOrdering.setStyleName("field-hint");
        acmePanel.add(acmeOrdering);
        acmeError.setStyleName("flash warn");
        acmePanel.add(acmeError);
        acmeOrder.setStyleName("button");
        acmeOrder.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                orderCertificate();
            }
        });
        acmePanel.add(Forms.formActions(acmeOrder));
        return acmePanel;
    }

    private FlowPanel networksEditor() {
        FlowPanel box = new FlowPanel();
        box.add(new HTML(UiTemplates.HEADINGS.h3(text.networks())));
        Label hint = new Label(text.networksHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        networkInput.setWidth("100%");
        networkInput.getElement().setAttribute("placeholder", text.networkPlaceholder());
        networkInput.addKeyDownHandler(new KeyDownHandler() {
            @Override
            public void onKeyDown(KeyDownEvent event) {
                if (event.getNativeKeyCode() == KeyCodes.KEY_ENTER) {
                    addNetwork();
                }
            }
        });
        box.add(networkInput);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                addNetwork();
            }
        });
        box.add(Forms.formActions(add));
        box.add(networksHost);
        return box;
    }

    private FlowPanel headersEditor() {
        FlowPanel box = new FlowPanel();
        box.add(new HTML(UiTemplates.HEADINGS.h3(text.headers())));
        Label hint = new Label(text.headersHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        headerName.setWidth("100%");
        headerName.getElement().setAttribute("placeholder", text.headerNamePlaceholder());
        headerValue.setWidth("100%");
        headerValue.getElement().setAttribute("placeholder", text.headerValuePlaceholder());
        KeyDownHandler enter = new KeyDownHandler() {
            @Override
            public void onKeyDown(KeyDownEvent event) {
                if (event.getNativeKeyCode() == KeyCodes.KEY_ENTER) {
                    addHeader();
                }
            }
        };
        headerName.addKeyDownHandler(enter);
        headerValue.addKeyDownHandler(enter);
        headersHost.setStyleName("table-wrap");
        box.add(headersHost);
        return box;
    }

    private FlowPanel tablePanel() {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(text.sites())));
        Label hint = new Label(text.rowHint());
        hint.setStyleName("muted");
        panel.add(hint);
        panel.add(tableHost);
        return panel;
    }

    private void load(final boolean fillListener) {
        shell.getRelay().getSitesPage(new AsyncCallback<SitesPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(SitesPageGWTDTO result) {
                loaded = result;
                if (fillListener) {
                    siteEnabled.setValue(result.isEnabled());
                    bindHost.fill(result.getBindHostOptions(), result.getBindHost());
                    port.setIntValue(result.getPort());
                }
                runtime.setText(text.runtime(result.isRunning()
                        ? AppMessages.COMMON.running() : AppMessages.COMMON.stopped()));
                if (editingId != null ? find(editingId) == null : fillListener) {
                    clearForm();
                }
                render();
                scheduleOrderingPoll();
            }
        });
    }

    private void scheduleOrderingPoll() {
        orderingPoll.cancel();
        if (loaded == null) {
            return;
        }
        for (SiteRowGWTDTO site : loaded.getSites()) {
            if (site.isAcmeOrdering()) {
                orderingPoll.schedule(ORDERING_POLL_MS);
                return;
            }
        }
    }

    private void render() {
        renderTable();
        renderNetworks();
        renderHeaders();
        renderCertificateState();
    }

    private void renderTable() {
        tableHost.clear();
        final List<SiteRowGWTDTO> sites = loaded == null ? new ArrayList<SiteRowGWTDTO>() : loaded.getSites();
        if (sites.isEmpty()) {
            tableHost.setStyleName("");
            Label empty = new Label(text.noSites());
            empty.setStyleName("muted");
            tableHost.add(empty);
            return;
        }
        tableHost.setStyleName("table-wrap");
        final FlexTable table = new FlexTable();
        table.setStyleName("users-table route-table");
        Tables.header(table, text.colName(), text.colUpstream(), text.colCertificate(), text.colNetworks(),
                text.colEnabled(), "");
        int row = 1;
        for (final SiteRowGWTDTO site : sites) {
            table.setText(row, 0, value(site.getName()));
            table.setText(row, 1, value(site.getUpstreamHost()) + ":" + value(site.getUpstreamPort()));
            table.setText(row, 2, certificateSummary(site));
            table.setText(row, 3, site.getAllows().isEmpty()
                    ? text.anyNetwork() : Integer.toString(site.getAllows().size()));
            table.setText(row, 4, site.isEnabled() ? AppMessages.COMMON.yes() : AppMessages.COMMON.no());
            FlowPanel actions = new FlowPanel();
            actions.setStyleName("actions");
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    deleteSite(site);
                }
            });
            actions.add(remove);
            table.setWidget(row, 5, actions);
            table.getRowFormatter().addStyleName(row, "route-row");
            if (editingId != null && editingId.equals(site.getId())) {
                table.getRowFormatter().addStyleName(row, "route-selected");
            }
            row++;
        }
        table.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                HTMLTable.Cell cell = table.getCellForEvent(event);
                if (cell == null || cell.getRowIndex() < 1 || cell.getCellIndex() == 5) {
                    return;
                }
                int index = cell.getRowIndex() - 1;
                if (index >= sites.size()) {
                    return;
                }
                fillForm(sites.get(index));
                render();
            }
        });
        CellCopy.install(table);
        tableHost.add(table);
    }

    private String certificateSummary(SiteRowGWTDTO site) {
        String label = sourceLabel(site.getCertificateSource());
        TlsStatusGWTDTO tls = site.getTlsStatus();
        if (tls == null || !tls.isValidPair() || tls.getNotAfter() == null) {
            return text.certificateMissing(label);
        }
        return text.certificateUntil(label, tls.getNotAfter());
    }

    private String sourceLabel(SiteCertificateSourceGWT value) {
        if (value == SiteCertificateSourceGWT.ACME) {
            return encryption.tabAcme();
        }
        if (value == SiteCertificateSourceGWT.SELF_SIGNED) {
            return encryption.tabSelfSigned();
        }
        return encryption.tabManual();
    }

    private void renderNetworks() {
        networksHost.clear();
        if (networks.isEmpty()) {
            networksHost.setStyleName("");
            return;
        }
        networksHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, AppMessages.RELAY.network(), "");
        int row = 1;
        for (final String cidr : networks) {
            table.setText(row, 0, cidr);
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    networks.remove(cidr);
                    renderNetworks();
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        networksHost.add(table);
    }

    private void renderHeaders() {
        headersHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table request-headers-table");
        Tables.header(table, text.headerName(), text.headerValue(), "");
        int row = 1;
        for (final SiteHeaderRowGWTDTO header : headers) {
            table.setText(row, 0, value(header.getName()));
            table.getCellFormatter().addStyleName(row, 0, "cell-ellipsis");
            table.setText(row, 1, value(header.getValue()));
            table.getCellFormatter().addStyleName(row, 1, "cell-ellipsis");
            FlowPanel actions = new FlowPanel();
            actions.setStyleName("actions");
            Button remove = new Button("−");
            remove.setStyleName("btn-icon danger-fill");
            remove.setTitle(text.remove(value(header.getName())));
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    headers.remove(header);
                    renderHeaders();
                }
            });
            actions.add(remove);
            table.setWidget(row, 2, actions);
            row++;
        }
        table.setWidget(row, 0, headerName);
        table.setWidget(row, 1, headerValue);
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button add = new Button("+");
        add.setStyleName("btn-icon success");
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                addHeader();
            }
        });
        actions.add(add);
        table.setWidget(row, 2, actions);
        CellCopy.install(table);
        headersHost.add(table);
    }

    private void renderCertificateState() {
        SiteRowGWTDTO site = editingId == null ? null : find(editingId);
        acmeTerms.setVisible(loaded != null && !loaded.isAcmeTermsAccepted());
        boolean ordering = site != null && site.isAcmeOrdering();
        acmeOrdering.setVisible(ordering);
        String error = site == null ? null : site.getAcmeError();
        acmeError.setText(error == null ? "" : text.acmeError(error));
        acmeError.setVisible(error != null && !error.isEmpty());
        acmeOrder.setEnabled(!ordering);

        statusPanel.clear();
        TlsStatusGWTDTO tls = site == null ? null : site.getTlsStatus();
        if (site == null) {
            statusPanel.setVisible(false);
            return;
        }
        statusPanel.setVisible(true);
        if (tls == null || tls.getSubject() == null || tls.getSubject().isEmpty()) {
            Label none = new Label(text.noCertificate());
            none.setStyleName("muted");
            statusPanel.add(none);
        } else {
            Label subject = new Label(encryption.subject() + " " + tls.getSubject());
            subject.setStyleName("muted");
            statusPanel.add(subject);
            if (tls.getNotBefore() != null && tls.getNotAfter() != null) {
                Label validity = new Label(encryption.validity(tls.getNotBefore(), tls.getNotAfter()));
                validity.setStyleName("muted");
                statusPanel.add(validity);
            }
        }
        if (tls != null && tls.getWarningValidation() != null && !tls.getWarningValidation().isEmpty()) {
            Label warn = new Label(tls.getWarningValidation());
            warn.setStyleName("flash warn");
            statusPanel.add(warn);
        }
    }

    private void showManual() {
        showSource(SiteCertificateSourceGWT.MANUAL);
    }

    private void showAcme() {
        showSource(SiteCertificateSourceGWT.ACME);
    }

    private void showSource(SiteCertificateSourceGWT selected) {
        source = selected == null ? SiteCertificateSourceGWT.MANUAL : selected;
        manualPage.setVisible(source == SiteCertificateSourceGWT.MANUAL);
        acmePanel.setVisible(source == SiteCertificateSourceGWT.ACME);
        selfSignedPage.setVisible(source == SiteCertificateSourceGWT.SELF_SIGNED);
        manualTab.setStyleName(source == SiteCertificateSourceGWT.MANUAL ? "dash-tab active" : "dash-tab");
        acmeTab.setStyleName(source == SiteCertificateSourceGWT.ACME ? "dash-tab active" : "dash-tab");
        selfSignedTab.setStyleName(source == SiteCertificateSourceGWT.SELF_SIGNED ? "dash-tab active" : "dash-tab");
    }

    private void fillForm(SiteRowGWTDTO site) {
        editingId = site.getId();
        publicName.setText(value(site.getName()));
        upstreamHost.setText(value(site.getUpstreamHost()));
        upstreamPort.setText(value(site.getUpstreamPort()));
        enabled.setValue(site.isEnabled());
        proxyRedirect.setValue(site.isProxyRedirect());
        manualPage.apply(site);
        selfSignedPage.apply(site);
        showSource(site.getCertificateSource());
        networks.clear();
        networks.addAll(site.getAllows());
        headers.clear();
        for (SiteHeaderRowGWTDTO header : site.getHeaders()) {
            headers.add(new SiteHeaderRowGWTDTO(header.getName(), header.getValue()));
        }
        networkInput.setText("");
        headerName.setText("");
        headerValue.setText("");
    }

    /** A new site starts with the default headers from the server. */
    private void clearForm() {
        editingId = null;
        publicName.setText("");
        upstreamHost.setText("");
        upstreamPort.setText("80");
        enabled.setValue(true);
        proxyRedirect.setValue(false);
        manualPage.apply(new SiteRowGWTDTO());
        selfSignedPage.apply(new SiteRowGWTDTO());
        showManual();
        networks.clear();
        headers.clear();
        if (loaded != null) {
            for (SiteHeaderRowGWTDTO header : loaded.getDefaultHeaders()) {
                headers.add(new SiteHeaderRowGWTDTO(header.getName(), header.getValue()));
            }
        }
        networkInput.setText("");
        headerName.setText("");
        headerValue.setText("");
    }

    private void addNetwork() {
        String cidr = networkInput.getText() == null ? "" : networkInput.getText().trim();
        if (cidr.isEmpty()) {
            shell.showFlash(text.enterNetwork(), false);
            return;
        }
        if (!networks.contains(cidr)) {
            networks.add(cidr);
        }
        networkInput.setText("");
        renderNetworks();
    }

    private void addHeader() {
        String name = headerName.getText() == null ? "" : headerName.getText().trim();
        if (name.isEmpty()) {
            shell.showFlash(text.enterHeaderName(), false);
            return;
        }
        for (SiteHeaderRowGWTDTO header : headers) {
            if (header.getName() != null && header.getName().equalsIgnoreCase(name)) {
                shell.showFlash(text.headerListed(name), false);
                return;
            }
        }
        String headerText = headerValue.getText() == null ? "" : headerValue.getText().trim();
        headers.add(new SiteHeaderRowGWTDTO(name, headerText));
        headerName.setText("");
        headerValue.setText("");
        renderHeaders();
        headerName.setFocus(true);
    }

    private void saveListener() {
        SitesPageGWTDTO form = new SitesPageGWTDTO();
        form.setEnabled(siteEnabled.getValue());
        form.setBindHost(bindHost.selected());
        Integer value = port.getIntValue();
        form.setPort(value == null ? 0 : value);
        shell.getRelay().saveSiteSettings(form, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
                load(false);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.listenerSaved(), true);
                load(true);
            }
        });
    }

    private void saveSite() {
        SiteRowGWTDTO form = new SiteRowGWTDTO();
        form.setId(editingId);
        form.setName(publicName.getText());
        form.setUpstreamHost(upstreamHost.getText());
        form.setUpstreamPort(upstreamPort.getText());
        form.setEnabled(enabled.getValue());
        form.setProxyRedirect(proxyRedirect.getValue());
        form.setCertificateSource(source);
        manualPage.write(form);
        selfSignedPage.write(form);
        form.setAllows(new ArrayList<String>(networks));
        form.setHeaders(new ArrayList<SiteHeaderRowGWTDTO>(headers));
        shell.getRelay().saveSite(form, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.siteSaved(), true);
                clearForm();
                load(false);
            }
        });
    }

    private void deleteSite(final SiteRowGWTDTO site) {
        if (site.getId() == null || !Window.confirm(text.deleteConfirm(value(site.getName())))) {
            return;
        }
        shell.getRelay().deleteSite(site.getId(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.siteDeleted(), true);
                if (site.getId().equals(editingId)) {
                    clearForm();
                }
                load(false);
            }
        });
    }

    private void orderCertificate() {
        SiteRowGWTDTO site = editingId == null ? null : find(editingId);
        if (site == null || site.getId() == null) {
            Window.alert(text.acmeSaveFirst());
            return;
        }
        if (site.getCertificateSource() != SiteCertificateSourceGWT.ACME || source != SiteCertificateSourceGWT.ACME) {
            Window.alert(text.acmeSaveFirst());
            return;
        }
        shell.getRelay().orderSiteCertificate(site.getId(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.acmeOrderQueued(), true);
                load(false);
            }
        });
    }

    private SiteRowGWTDTO find(Long id) {
        if (loaded == null || id == null) {
            return null;
        }
        for (SiteRowGWTDTO site : loaded.getSites()) {
            if (id.equals(site.getId())) {
                return site;
            }
        }
        return null;
    }

    private static String value(String text) {
        return text == null ? "" : text;
    }
}
