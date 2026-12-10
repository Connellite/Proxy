package io.github.connellite.proxy.client.ui.tunnel;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.TunnelMessages;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelForwardRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPeerRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelStationRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelTokenRowGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.AutoRefresh;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.ArrayList;
import java.util.List;

public class TunnelPage extends Composite {

    private final AppShell shell;
    private final TunnelMessages text = AppMessages.TUNNEL;
    private final FlowPanel relayPanel = new FlowPanel();
    private final FlowPanel connectionPanel = new FlowPanel();
    private final Anchor relayTab = new Anchor(text.tabRelay());
    private final Anchor connectionTab = new Anchor(text.tabConnection());

    private final CheckBox relayEnabled = Forms.checkbox(text.relayEnabled());
    private final BindHostList relayBind = new BindHostList();
    private final PlainIntegerBox relayPort = new PlainIntegerBox();
    private final TextBox tokenDescription = new TextBox();
    private final FlowPanel tokenHost = new FlowPanel();
    private final HTML fingerprint = new HTML();
    private final Label certificateHint = new Label(text.noCertificate());
    private final TextBox allowInput = new TextBox();
    private final FlowPanel allowHost = new FlowPanel();
    private final FlowPanel stationHost = new FlowPanel();
    private FlexTable stationTable;
    private FlexTable peerTable;

    private final HTML stationCode = new HTML();
    private final CheckBox clientEnabled = Forms.checkbox(text.connectToRelay());
    private final TextBox clientServer = new TextBox();
    private final TextBox clientToken = new TextBox();
    private final TextBox clientFingerprint = new TextBox();
    private final FlowPanel forwardHost = new FlowPanel();
    private final TextBox forwardLabel = new TextBox();
    private final TextBox forwardListenHost = new TextBox();
    private final PlainIntegerBox forwardListenPort = new PlainIntegerBox();
    private final TextBox forwardTargetHost = new TextBox();
    private final PlainIntegerBox forwardTargetPort = new PlainIntegerBox();
    private final FlowPanel dialHost = new FlowPanel();
    private final TextBox dialInput = new TextBox();
    private final Label clientState = new Label();
    private FlexTable forwardTable;
    private final List<Long> forwardIds = new ArrayList<Long>();
    private FlexTable dialTable;
    private final List<Long> dialIds = new ArrayList<Long>();
    private final Label incoming = new Label();
    private final FlowPanel peerHost = new FlowPanel();
    private final TextBox peerUuid = new TextBox();
    private final CheckBox peerAuto = Forms.checkbox(text.whenBoth());
    private boolean rendering;
    private boolean refreshing;

    public TunnelPage(AppShell shell) {
        this.shell = shell;
        relayPort.setMin(1);
        relayPort.setMax(65535);
        forwardListenPort.setMin(1);
        forwardListenPort.setMax(65535);
        forwardTargetPort.setMin(1);
        forwardTargetPort.setMax(65535);
        forwardLabel.setMaxLength(256);
        forwardListenHost.setText("127.0.0.1");
        certificateHint.setStyleName("field-hint");
        clientState.setStyleName("hint");
        incoming.setStyleName("hint");

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        AutoRefresh refresh = new AutoRefresh(new AutoRefresh.Callback() {
            @Override
            public void onRefresh() {
                refreshLive();
            }
        });
        shell.attachRefresh(refresh);
        header.add(refresh);
        root.add(header);
        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        root.add(hint);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        relayTab.setHref("#");
        connectionTab.setHref("#");
        relayTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showRelay();
            }
        });
        connectionTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showConnection();
            }
        });
        tabs.add(relayTab);
        tabs.add(connectionTab);
        root.add(tabs);

        relayPanel.add(listenerPanel());
        relayPanel.add(accessPanel());
        relayPanel.add(networkPanel());
        relayPanel.add(stationPanel());
        connectionPanel.add(identityPanel());
        connectionPanel.add(clientPanel());
        connectionPanel.add(forwardsPanel());
        connectionPanel.add(dialPanel());
        connectionPanel.add(peersPanel());
        root.add(relayPanel);
        root.add(connectionPanel);
        initWidget(root);
        CellCopy.installCode(fingerprint);
        CellCopy.installCode(stationCode);
        showRelay();
        load();
    }

    private FlowPanel listenerPanel() {
        FlowPanel box = panel(text.listener());
        box.add(relayEnabled);
        box.add(Forms.twoCol(Forms.field(text.address(), relayBind), Forms.field(text.port(), relayPort)));
        Button save = new Button(AppMessages.COMMON.save());
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                Integer port = relayPort.getIntValue();
                if (port == null) {
                    return;
                }
                shell.getTunnel().saveRelay(relayEnabled.getValue(), relayBind.selected(), port, reload(text.settingsSaved()));
            }
        });
        box.add(Forms.formActions(save));
        return box;
    }

    private FlowPanel accessPanel() {
        FlowPanel box = panel(text.access());
        box.add(Forms.field(text.fingerprint(), fingerprint));
        box.add(certificateHint);
        box.add(tokenHost);
        tokenDescription.setMaxLength(256);
        box.add(Forms.field(text.description(), tokenDescription));
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().addToken(tokenDescription.getText(), new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        tokenDescription.setText("");
                        shell.showFlash(text.tokenAdded(), true);
                        load();
                    }
                });
            }
        });
        box.add(Forms.formActions(add));
        return box;
    }

    private FlowPanel networkPanel() {
        FlowPanel box = panel(text.networks());
        Label hint = new Label(text.networkHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        allowInput.setWidth("100%");
        box.add(allowInput);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().saveAllow(allowInput.getText(), new AsyncCallback<Void>() {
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
        });
        box.add(Forms.formActions(add));
        box.add(allowHost);
        return box;
    }

    private FlowPanel stationPanel() {
        FlowPanel box = panel(text.stations());
        box.add(stationHost);
        return box;
    }

    private FlowPanel identityPanel() {
        FlowPanel box = panel(text.thisStation());
        box.add(stationCode);
        return box;
    }

    private FlowPanel clientPanel() {
        FlowPanel box = panel(text.connection());
        box.add(clientEnabled);
        box.add(Forms.field(text.relayAddress(), clientServer));
        box.add(Forms.field(text.relayToken(), clientToken));
        box.add(Forms.field(text.fingerprint(), clientFingerprint));
        Button save = new Button(AppMessages.COMMON.save());
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().saveClient(clientEnabled.getValue(), clientServer.getText(),
                        clientToken.getText(), clientFingerprint.getText(), reload(text.settingsSaved()));
            }
        });
        box.add(Forms.formActions(save));
        box.add(clientState);
        box.add(incoming);
        return box;
    }

    private FlowPanel forwardsPanel() {
        FlowPanel box = panel(text.forwards());
        Label hint = new Label(text.forwardHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        box.add(forwardHost);
        box.add(Forms.field(text.label(), forwardLabel));
        box.add(Forms.twoCol(
                Forms.field(text.localHost(), forwardListenHost),
                Forms.field(text.localPort(), forwardListenPort)));
        box.add(Forms.twoCol(
                Forms.field(text.targetHost(), forwardTargetHost),
                Forms.field(text.targetPort(), forwardTargetPort)));
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                Integer local = forwardListenPort.getIntValue();
                Integer target = forwardTargetPort.getIntValue();
                if (local == null || target == null) {
                    return;
                }
                shell.getTunnel().saveForward(forwardLabel.getText(), forwardListenHost.getText(), local,
                        forwardTargetHost.getText(), target, new AsyncCallback<Void>() {
                            @Override
                            public void onFailure(Throwable caught) {
                                Rpc.showFailure(caught);
                            }

                            @Override
                            public void onSuccess(Void result) {
                                forwardLabel.setText("");
                                forwardTargetHost.setText("");
                                forwardTargetPort.setText("");
                                shell.showFlash(text.forwardSaved(), true);
                                load();
                            }
                        });
            }
        });
        box.add(Forms.formActions(add));
        return box;
    }

    private FlowPanel dialPanel() {
        FlowPanel box = panel(text.dialAllow());
        Label hint = new Label(text.dialAllowHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        box.add(dialHost);
        dialInput.setWidth("100%");
        box.add(dialInput);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().saveDialAllow(dialInput.getText(), new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        dialInput.setText("");
                        shell.showFlash(text.dialSaved(), true);
                        load();
                    }
                });
            }
        });
        box.add(Forms.formActions(add));
        return box;
    }

    private FlowPanel peersPanel() {
        FlowPanel box = panel(text.saved());
        box.add(peerHost);
        box.add(Forms.field(text.peerCode(), peerUuid));
        box.add(peerAuto);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().savePeer(peerUuid.getText(), peerAuto.getValue(), new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        peerUuid.setText("");
                        peerAuto.setValue(false);
                        shell.showFlash(text.peerSaved(), true);
                        load();
                    }
                });
            }
        });
        box.add(Forms.formActions(add));
        return box;
    }

    private static FlowPanel panel(String title) {
        FlowPanel box = new FlowPanel();
        box.setStyleName("panel form");
        box.add(new HTML(UiTemplates.HEADINGS.h2(title)));
        return box;
    }

    private void load() {
        shell.getTunnel().getTunnelPage(new AsyncCallback<TunnelPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(TunnelPageGWTDTO result) {
                render(result);
            }
        });
    }

    private void refreshLive() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        shell.getTunnel().getTunnelPage(new AsyncCallback<TunnelPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                refreshing = false;
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(TunnelPageGWTDTO result) {
                refreshing = false;
                applyLive(result);
            }
        });
    }

    private void render(TunnelPageGWTDTO page) {
        rendering = true;
        relayEnabled.setValue(page.isRelayEnabled());
        relayBind.fill(page.getBindHostOptions(), page.getRelayBindHost());
        relayPort.setIntValue(page.getRelayPort());
        code(fingerprint, page.getFingerprint());
        certificateHint.setVisible(page.getFingerprint() == null || page.getFingerprint().isEmpty());
        renderTokens(page.getTokens());
        renderAllows(page.getAllows());
        code(stationCode, page.getStationUuid());
        clientEnabled.setValue(page.isClientEnabled());
        clientServer.setText(page.getClientServer() == null ? "" : page.getClientServer());
        clientToken.setText(page.getClientToken() == null ? "" : page.getClientToken());
        clientFingerprint.setText(page.getClientFingerprint() == null ? "" : page.getClientFingerprint());
        applyLive(page);
        rendering = false;
    }

    private void applyLive(TunnelPageGWTDTO page) {
        applyClientStatus(page);
        applyForwards(page.getForwards());
        applyDialAllows(page.getDialAllows());
        applyStations(page.getStations());
        applyPeers(page.getPeers());
    }

    private void applyClientStatus(TunnelPageGWTDTO page) {
        if (page.isClientConnected()) {
            clientState.setText(text.online());
        } else if (page.isClientRefused()) {
            clientState.setText(text.clientRefused());
        } else {
            clientState.setText(text.clientOffline());
        }
        if (page.getIncomingPeer() == null || page.getIncomingPeer().isEmpty()) {
            incoming.setText("");
            incoming.setVisible(false);
        } else {
            incoming.setText(text.incoming(page.getIncomingPeer()));
            incoming.setVisible(true);
        }
    }

    private void renderTokens(List<TunnelTokenRowGWTDTO> rows) {
        tokenHost.clear();
        if (rows == null || rows.isEmpty()) {
            tokenHost.setStyleName("");
            return;
        }
        tokenHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.relayToken(), text.description(), "");
        int row = 1;
        for (final TunnelTokenRowGWTDTO token : rows) {
            table.setText(row, 0, token.getToken() == null ? "" : token.getToken());
            table.setText(row, 1, token.getDescription() == null ? "" : token.getDescription());
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deleteToken(token.getId(), reload(text.tokenDeleted()));
                }
            });
            table.setWidget(row, 2, remove);
            row++;
        }
        CellCopy.install(table);
        tokenHost.add(table);
    }

    private void renderAllows(List<RelayAllowRowGWTDTO> rows) {
        allowHost.clear();
        if (rows == null || rows.isEmpty()) {
            allowHost.setStyleName("");
            return;
        }
        allowHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.networks(), "");
        int row = 1;
        for (final RelayAllowRowGWTDTO allow : rows) {
            table.setText(row, 0, allow.getCidr());
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deleteAllow(allow.getId(), reload(text.networkDeleted()));
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        allowHost.add(table);
    }

    private void applyForwards(List<TunnelForwardRowGWTDTO> rows) {
        if (sameForwards(rows)) {
            int row = 1;
            for (TunnelForwardRowGWTDTO forward : rows) {
                forwardTable.setText(row, 3, forward.getConnect() == null ? "" : forward.getConnect());
                row++;
            }
            return;
        }
        renderForwards(rows);
    }

    private void renderForwards(List<TunnelForwardRowGWTDTO> rows) {
        forwardHost.clear();
        forwardTable = null;
        forwardIds.clear();
        if (rows == null || rows.isEmpty()) {
            forwardHost.setStyleName("");
            return;
        }
        forwardHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        forwardTable = table;
        table.setStyleName("users-table");
        Tables.header(table, text.label(), text.localHost(), text.target(), text.how(), "");
        int row = 1;
        for (final TunnelForwardRowGWTDTO forward : rows) {
            forwardIds.add(forward.getId());
            table.setText(row, 0, forward.getLabel() == null ? "" : forward.getLabel());
            table.setText(row, 1, endpoint(forward.getListenHost(), forward.getListenPort()));
            table.setText(row, 2, endpoint(forward.getTargetHost(), forward.getTargetPort()));
            table.setText(row, 3, forward.getConnect() == null ? "" : forward.getConnect());
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deleteForward(forward.getId(), reload(text.forwardDeleted()));
                }
            });
            table.setWidget(row, 4, remove);
            row++;
        }
        CellCopy.install(table);
        forwardHost.add(table);
    }

    private boolean sameForwards(List<TunnelForwardRowGWTDTO> rows) {
        int count = rows == null ? 0 : rows.size();
        if (forwardTable == null || forwardIds.size() != count) {
            return count == 0 && forwardTable == null;
        }
        if (forwardTable.getRowCount() - 1 != count) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            TunnelForwardRowGWTDTO forward = rows.get(i);
            if (forward.getId() == null || !forward.getId().equals(forwardIds.get(i))) {
                return false;
            }
            if (!endpoint(forward.getListenHost(), forward.getListenPort()).equals(forwardTable.getText(i + 1, 1))) {
                return false;
            }
            if (!endpoint(forward.getTargetHost(), forward.getTargetPort()).equals(forwardTable.getText(i + 1, 2))) {
                return false;
            }
            String label = forward.getLabel() == null ? "" : forward.getLabel();
            if (!label.equals(forwardTable.getText(i + 1, 0))) {
                return false;
            }
        }
        return true;
    }

    private void applyDialAllows(List<RelayAllowRowGWTDTO> rows) {
        if (sameDial(rows)) {
            return;
        }
        renderDial(rows);
    }

    private void renderDial(List<RelayAllowRowGWTDTO> rows) {
        dialHost.clear();
        dialTable = null;
        dialIds.clear();
        if (rows == null || rows.isEmpty()) {
            dialHost.setStyleName("");
            return;
        }
        dialHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        dialTable = table;
        table.setStyleName("users-table");
        Tables.header(table, text.dialAllow(), "");
        int row = 1;
        for (final RelayAllowRowGWTDTO allow : rows) {
            dialIds.add(allow.getId());
            table.setText(row, 0, allow.getCidr());
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deleteDialAllow(allow.getId(), reload(text.dialDeleted()));
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        dialHost.add(table);
    }

    private boolean sameDial(List<RelayAllowRowGWTDTO> rows) {
        int count = rows == null ? 0 : rows.size();
        if (dialTable == null || dialIds.size() != count) {
            return count == 0 && dialTable == null;
        }
        if (dialTable.getRowCount() - 1 != count) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            RelayAllowRowGWTDTO allow = rows.get(i);
            if (allow.getId() == null || !allow.getId().equals(dialIds.get(i))) {
                return false;
            }
            if (allow.getCidr() == null || !allow.getCidr().equals(dialTable.getText(i + 1, 0))) {
                return false;
            }
        }
        return true;
    }

    private static String endpoint(String host, int port) {
        return (host == null ? "" : host) + ":" + port;
    }

    private void applyStations(List<TunnelStationRowGWTDTO> rows) {
        if (sameColumn(stationTable, rows == null ? null : stationCodes(rows))) {
            if (rows == null) {
                return;
            }
            int row = 1;
            for (TunnelStationRowGWTDTO station : rows) {
                stationTable.setText(row, 1, station.isOnline() ? text.online() : text.offline());
                row++;
            }
            return;
        }
        renderStations(rows);
    }

    private void renderStations(List<TunnelStationRowGWTDTO> rows) {
        stationHost.clear();
        stationTable = null;
        if (rows == null || rows.isEmpty()) {
            stationHost.setStyleName("");
            return;
        }
        stationHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        stationTable = table;
        table.setStyleName("users-table");
        Tables.header(table, text.code(), text.state());
        int row = 1;
        for (TunnelStationRowGWTDTO station : rows) {
            table.setText(row, 0, station.getUuid());
            table.setText(row, 1, station.isOnline() ? text.online() : text.offline());
            row++;
        }
        CellCopy.install(table);
        stationHost.add(table);
    }

    private void applyPeers(List<TunnelPeerRowGWTDTO> rows) {
        if (sameColumn(peerTable, rows == null ? null : peerCodes(rows))) {
            if (rows == null) {
                return;
            }
            int row = 1;
            for (TunnelPeerRowGWTDTO peer : rows) {
                peerTable.setText(row, 2, peer.getState() == null ? "" : peer.getState());
                row++;
            }
            return;
        }
        boolean wasRendering = rendering;
        rendering = true;
        renderPeers(rows);
        rendering = wasRendering;
    }

    private void renderPeers(List<TunnelPeerRowGWTDTO> rows) {
        peerHost.clear();
        peerTable = null;
        if (rows == null || rows.isEmpty()) {
            peerHost.setStyleName("");
            return;
        }
        peerHost.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        peerTable = table;
        table.setStyleName("users-table");
        Tables.header(table, text.code(), text.whenBoth(), text.state(), "", "");
        int row = 1;
        for (final TunnelPeerRowGWTDTO peer : rows) {
            table.setText(row, 0, peer.getUuid());
            CheckBox auto = Forms.checkbox("");
            auto.setValue(peer.isAutoConnect());
            auto.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
                @Override
                public void onValueChange(ValueChangeEvent<Boolean> event) {
                    if (rendering) {
                        return;
                    }
                    shell.getTunnel().savePeer(peer.getUuid(), event.getValue(), reload(text.peerSaved()));
                }
            });
            table.setWidget(row, 1, auto);
            table.setText(row, 2, peer.getState() == null ? "" : peer.getState());
            Button connect = new Button(text.connect());
            connect.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().connectPeer(peer.getUuid(), reload(text.peerConnecting()));
                }
            });
            table.setWidget(row, 3, connect);
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deletePeer(peer.getId(), reload(text.peerDeleted()));
                }
            });
            table.setWidget(row, 4, remove);
            row++;
        }
        CellCopy.install(table);
        peerHost.add(table);
    }

    private static List<String> stationCodes(List<TunnelStationRowGWTDTO> rows) {
        List<String> codes = new ArrayList<String>();
        for (TunnelStationRowGWTDTO station : rows) {
            codes.add(station.getUuid() == null ? "" : station.getUuid());
        }
        return codes;
    }

    private static List<String> peerCodes(List<TunnelPeerRowGWTDTO> rows) {
        List<String> codes = new ArrayList<String>();
        for (TunnelPeerRowGWTDTO peer : rows) {
            codes.add(peer.getUuid() == null ? "" : peer.getUuid());
        }
        return codes;
    }

    private static boolean sameColumn(FlexTable table, List<String> codes) {
        int count = codes == null ? 0 : codes.size();
        if (table == null) {
            return count == 0;
        }
        if (table.getRowCount() - 1 != count) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            if (!codes.get(i).equals(table.getText(i + 1, 0))) {
                return false;
            }
        }
        return true;
    }

    private AsyncCallback<Void> reload(final String okMessage) {
        return new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(okMessage, true);
                load();
            }
        };
    }

    private void showRelay() {
        relayPanel.setVisible(true);
        connectionPanel.setVisible(false);
        relayTab.setStyleName("dash-tab active");
        connectionTab.setStyleName("dash-tab");
    }

    private void showConnection() {
        relayPanel.setVisible(false);
        connectionPanel.setVisible(true);
        relayTab.setStyleName("dash-tab");
        connectionTab.setStyleName("dash-tab active");
    }

    private static void code(HTML html, String value) {
        String text = value == null ? "" : value;
        html.setHTML("<code>" + SafeHtmlUtils.htmlEscape(text) + "</code>");
    }
}
