package io.github.connellite.proxy.client.ui.tunnel;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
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
import io.github.connellite.proxy.client.messages.TunnelMessages;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelStationRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelTokenRowGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.ArrayList;
import java.util.List;

/** Relay tab: listener, access tokens, allow networks, and stations on this relay. */
class TunnelRelayPage extends Composite {

    private final AppShell shell;
    private final TunnelPage tunnel;
    private final TunnelMessages text = AppMessages.TUNNEL;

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

    TunnelRelayPage(AppShell shell, TunnelPage tunnel) {
        this.shell = shell;
        this.tunnel = tunnel;
        relayPort.setMin(1);
        relayPort.setMax(65535);
        certificateHint.setStyleName("field-hint");

        FlowPanel root = new FlowPanel();
        root.add(listenerPanel());
        root.add(accessPanel());
        root.add(networkPanel());
        root.add(stationPanel());
        initWidget(root);
        CellCopy.installCode(fingerprint);
    }

    void render(TunnelPageGWTDTO page) {
        relayEnabled.setValue(page.isRelayEnabled());
        relayBind.fill(page.getBindHostOptions(), page.getRelayBindHost());
        relayPort.setIntValue(page.getRelayPort());
        code(fingerprint, page.getFingerprint());
        certificateHint.setVisible(page.getFingerprint() == null || page.getFingerprint().isEmpty());
        renderTokens(page.getTokens());
        renderAllows(page.getAllows());
        applyLive(page);
    }

    void applyLive(TunnelPageGWTDTO page) {
        applyStations(page.getStations());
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
                shell.getTunnel().saveRelay(relayEnabled.getValue(), relayBind.selected(), port, tunnel.reload(text.settingsSaved()));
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
                        tunnel.load();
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
                        tunnel.load();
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
                    shell.getTunnel().deleteToken(token.getId(), tunnel.reload(text.tokenDeleted()));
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
                    shell.getTunnel().deleteAllow(allow.getId(), tunnel.reload(text.networkDeleted()));
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        allowHost.add(table);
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

    private static List<String> stationCodes(List<TunnelStationRowGWTDTO> rows) {
        List<String> codes = new ArrayList<String>();
        for (TunnelStationRowGWTDTO station : rows) {
            codes.add(station.getUuid() == null ? "" : station.getUuid());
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

    private static FlowPanel panel(String title) {
        FlowPanel box = new FlowPanel();
        box.setStyleName("panel form");
        box.add(new HTML(UiTemplates.HEADINGS.h2(title)));
        return box;
    }

    private static void code(HTML html, String value) {
        String shown = value == null ? "" : value;
        html.setHTML("<code>" + SafeHtmlUtils.htmlEscape(shown) + "</code>");
    }
}
