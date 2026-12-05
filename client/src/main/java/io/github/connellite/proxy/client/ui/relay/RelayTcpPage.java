package io.github.connellite.proxy.client.ui.relay;

import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.HTMLTable;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;

import java.util.List;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.messages.RelayMessages;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteModeGWT;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.util.AutoRefresh;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.EnumListBox;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

/** TCP relay, the address it advertises, and the routes both listeners share. */
public class RelayTcpPage extends Composite {

    private final AppShell shell;
    private final RelayMessages text = AppMessages.RELAY;
    private final CheckBox tcpEnabled = Forms.checkbox(text.enableTcp());
    private final CheckBox tcpUseUpstream = Forms.checkbox(text.tcpUseUpstream());
    private final BindHostList tcpBind = new BindHostList();
    private final PlainIntegerBox tcpPort = new PlainIntegerBox();
    private final TextBox advertised = new TextBox();
    private final TextBox tcpAllowInput = new TextBox();
    private final FlowPanel tcpAllowHost = new FlowPanel();
    private final TextBox routeName = new TextBox();
    private final EnumListBox<RelayRouteModeGWT> routeMode = new EnumListBox<>(RelayRouteModeGWT.values(),
            new EnumListBox.Labels<RelayRouteModeGWT>() {
                @Override
                public String label(RelayRouteModeGWT value) {
                    return AppMessages.routeMode(value);
                }
            });
    private final TextBox upstreamHost = new TextBox();
    private final TextBox upstreamPort = new TextBox();
    private final TextBox answerAddress = new TextBox();
    private final FlowPanel upstreamFields = Forms.twoCol(
            Forms.field(text.upstreamHost(), upstreamHost, text.upstreamHostHint()),
            Forms.field(text.upstreamPort(), upstreamPort, text.upstreamPortHint()));
    private final FlowPanel answerField = Forms.field(text.answerIp(), answerAddress, text.answerIpHint());
    private final CheckBox routeEnabled = Forms.checkbox(AppMessages.COMMON.enabled());
    private final FlowPanel tableHost = new FlowPanel();
    private Long editingRouteId;
    private final FlowPanel tcpLogTable = new FlowPanel();
    private RelayPageGWTDTO loaded;

    public RelayTcpPage(AppShell shell) {
        this.shell = shell;
        tcpPort.setMin(1);
        tcpPort.setMax(65535);
        upstreamPort.getElement().setAttribute("inputmode", "numeric");
        routeMode.select(RelayRouteModeGWT.RELAY);
        routeMode.addChangeHandler(new ChangeHandler() {
            @Override
            public void onChange(ChangeEvent event) {
                applyRouteMode();
            }
        });
        routeEnabled.setValue(true);
        applyRouteMode();

        FlowPanel root = new FlowPanel();
        FlowPanel addressPanel = new FlowPanel();
        addressPanel.setStyleName("panel form");
        addressPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.thisServer())));
        addressPanel.add(Forms.field(text.advertised(), advertised, text.advertisedHint()));
        root.add(addressPanel);

        FlowPanel tcpPanel = new FlowPanel();
        tcpPanel.setStyleName("panel form");
        tcpPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.tcp())));
        tcpPanel.add(tcpEnabled);
        tcpPanel.add(tcpUseUpstream);
        tcpPanel.add(Forms.twoCol(
                Forms.field(text.tcpBind(), tcpBind, AppMessages.COMMON.bindHint()),
                Forms.field(text.tcpPort(), tcpPort)));
        Label tcpHint = new Label(text.tcpHint());
        tcpHint.setStyleName("muted");
        tcpPanel.add(tcpHint);
        tcpPanel.add(allowEditor());
        root.add(tcpPanel);

        Button saveSettings = new Button(text.saveListeners());
        saveSettings.setStyleName("primary");
        saveSettings.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveSettings();
            }
        });
        FlowPanel saveRow = Forms.formActions(saveSettings);
        saveRow.addStyleName("settings-save");
        root.add(saveRow);

        FlowPanel routesPanel = new FlowPanel();
        routesPanel.setStyleName("panel form");
        routesPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.routes())));
        routesPanel.add(Forms.twoCol(
                Forms.field(text.routeName(), routeName, text.routeNameHint()),
                Forms.field(text.mode(), routeMode)));
        routesPanel.add(upstreamFields);
        routesPanel.add(answerField);
        routesPanel.add(routeEnabled);
        Button add = new Button(text.saveRoute());
        add.setStyleName("primary");
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveRoute();
            }
        });
        routesPanel.add(Forms.formActions(add));
        Label routeHint = new Label(text.routeHint());
        routeHint.setStyleName("muted");
        routesPanel.add(routeHint);
        tableHost.setVisible(false);
        routesPanel.add(tableHost);
        root.add(routesPanel);

        FlowPanel tcpLogPanel = new FlowPanel();
        tcpLogPanel.setStyleName("panel form");
        FlowPanel tcpLogHeader = new FlowPanel();
        tcpLogHeader.setStyleName("row-between");
        tcpLogHeader.add(new HTML(UiTemplates.HEADINGS.h2(text.recentTcp())));
        AutoRefresh tcpRefresh = new AutoRefresh(new AutoRefresh.Callback() {
            @Override
            public void onRefresh() {
                loadTcpLog();
            }
        });
        shell.attachRefresh(tcpRefresh);
        tcpLogHeader.add(tcpRefresh);
        tcpLogPanel.add(tcpLogHeader);
        tcpLogTable.setStyleName("table-wrap");
        tcpLogPanel.add(tcpLogTable);
        root.add(tcpLogPanel);
        initWidget(root);
    }

    public void refresh() {
        load();
        loadTcpLog();
    }

    private void applyRouteMode() {
        RelayRouteModeGWT mode = routeMode.selected(RelayRouteModeGWT.RELAY);
        boolean relay = mode == RelayRouteModeGWT.RELAY;
        upstreamFields.setVisible(relay);
        answerField.setVisible(!relay);
    }

    private void load() {
        shell.getRelay().getRelayPage(new AsyncCallback<RelayPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(RelayPageGWTDTO result) {
                loaded = result;
                tcpEnabled.setValue(result.isTcpEnabled());
                tcpUseUpstream.setValue(result.isTcpUseUpstream());
                tcpBind.fill(result.getBindHostOptions(), result.getTcpBindHost());
                tcpPort.setIntValue(result.getTcpPort());
                advertised.setText(result.getAdvertisedAddress() == null ? "" : result.getAdvertisedAddress());
                renderAllows(result.getTcpAllows());
                render(result);
            }
        });
    }

    private FlowPanel allowEditor() {
        FlowPanel box = new FlowPanel();
        Label title = new Label(text.allowedNetworks());
        title.getElement().getStyle().setProperty("fontWeight", "600");
        box.add(title);
        Label hint = new Label(text.allowedNetworksHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        tcpAllowInput.setWidth("100%");
        box.add(tcpAllowInput);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveAllow();
            }
        });
        box.add(Forms.formActions(add));
        tcpAllowHost.setVisible(false);
        box.add(tcpAllowHost);
        return box;
    }

    private void renderAllows(List<RelayAllowRowGWTDTO> rows) {
        tcpAllowHost.clear();
        if (rows == null || rows.isEmpty()) {
            tcpAllowHost.setStyleName("");
            tcpAllowHost.setVisible(false);
            return;
        }
        tcpAllowHost.setStyleName("table-wrap");
        tcpAllowHost.setVisible(true);
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.network(), "");
        int row = 1;
        for (RelayAllowRowGWTDTO allow : rows) {
            table.setText(row, 0, text(allow.getCidr()));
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
        tcpAllowHost.add(table);
    }

    private void saveAllow() {
        shell.getRelay().saveRelayTcpAllow(tcpAllowInput.getText(), new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                tcpAllowInput.setText("");
                shell.showFlash(text.networkSaved(), true);
                load();
            }
        });
    }

    private void deleteAllow(Long id) {
        if (id == null) {
            return;
        }
        shell.getRelay().deleteRelayTcpAllow(id, new AsyncCallback<Void>() {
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

    private void saveSettings() {
        if (loaded == null) {
            return;
        }
        loaded.setTcpEnabled(tcpEnabled.getValue());
        loaded.setTcpUseUpstream(tcpUseUpstream.getValue());
        loaded.setTcpBindHost(tcpBind.selected());
        loaded.setTcpPort(portOrZero(tcpPort));
        loaded.setAdvertisedAddress(advertised.getText());
        shell.getRelay().saveRelaySettings(loaded, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.listenersSaved(), true);
                load();
            }
        });
    }

    private void render(RelayPageGWTDTO page) {
        tableHost.clear();
        if (page.getRoutes() == null || page.getRoutes().isEmpty()) {
            tableHost.setStyleName("");
            tableHost.setVisible(false);
            return;
        }
        tableHost.setStyleName("table-wrap");
        tableHost.setVisible(true);
        FlexTable table = new FlexTable();
        table.setStyleName("users-table route-table");
        Tables.header(table,
                text.colName(), text.colMode(), text.colUpstream(), text.colAnswer(), text.colEnabled(), "");
        int row = 1;
        final List<RelayRouteRowGWTDTO> routes = page.getRoutes();
        for (RelayRouteRowGWTDTO route : routes) {
            table.setText(row, 0, route.getName());
            RelayRouteModeGWT mode = route.getMode() == null ? RelayRouteModeGWT.RELAY : route.getMode();
            table.setText(row, 1, AppMessages.routeMode(mode));
            String upstream = route.getUpstreamHost() == null || route.getUpstreamHost().isEmpty()
                    ? text.realAddress() : route.getUpstreamHost();
            if (mode == RelayRouteModeGWT.ADDRESS) {
                upstream = "";
            } else if (route.getUpstreamPort() != null && !route.getUpstreamPort().isEmpty()) {
                upstream = upstream + ":" + route.getUpstreamPort();
            }
            table.setText(row, 2, upstream);
            table.setText(row, 3, route.getAnswerAddress() == null ? "" : route.getAnswerAddress());
            table.setText(row, 4, route.isEnabled() ? AppMessages.COMMON.yes() : AppMessages.COMMON.no());
            FlowPanel actions = new FlowPanel();
            actions.setStyleName("actions");
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    delete(route.getId());
                }
            });
            actions.add(remove);
            table.setWidget(row, 5, actions);
            table.getRowFormatter().addStyleName(row, "route-row");
            if (editingRouteId != null && editingRouteId.equals(route.getId())) {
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
                if (index >= routes.size()) {
                    return;
                }
                fillRoute(routes.get(index));
                for (int i = 1; i < table.getRowCount(); i++) {
                    table.getRowFormatter().removeStyleName(i, "route-selected");
                }
                table.getRowFormatter().addStyleName(cell.getRowIndex(), "route-selected");
            }
        });
        CellCopy.install(table);
        tableHost.add(table);
    }

    private void fillRoute(RelayRouteRowGWTDTO route) {
        editingRouteId = route.getId();
        routeName.setText(text(route.getName()));
        selectMode(route.getMode());
        upstreamHost.setText(text(route.getUpstreamHost()));
        upstreamPort.setText(text(route.getUpstreamPort()));
        answerAddress.setText(text(route.getAnswerAddress()));
        routeEnabled.setValue(route.isEnabled());
        applyRouteMode();
    }

    private void selectMode(RelayRouteModeGWT mode) {
        routeMode.select(mode == null ? RelayRouteModeGWT.RELAY : mode);
    }

    private void clearRouteForm() {
        editingRouteId = null;
        routeName.setText("");
        upstreamHost.setText("");
        upstreamPort.setText("");
        answerAddress.setText("");
        routeEnabled.setValue(true);
        selectMode(RelayRouteModeGWT.RELAY);
        applyRouteMode();
    }

    private void saveRoute() {
        RelayRouteRowGWTDTO row = new RelayRouteRowGWTDTO();
        row.setId(editingRouteId);
        row.setName(routeName.getText());
        row.setMode(routeMode.selected(RelayRouteModeGWT.RELAY));
        row.setUpstreamHost(upstreamHost.getText());
        row.setUpstreamPort(upstreamPort.getText());
        row.setAnswerAddress(answerAddress.getText());
        row.setEnabled(routeEnabled.getValue());
        shell.getRelay().saveRelayRoute(row, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.routeSaved(), true);
                clearRouteForm();
                load();
            }
        });
    }

    private void delete(Long id) {
        if (id == null) {
            return;
        }
        final Long removed = id;
        shell.getRelay().deleteRelayRoute(id, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.routeDeleted(), true);
                if (removed.equals(editingRouteId)) {
                    clearRouteForm();
                }
                load();
            }
        });
    }

    private void loadTcpLog() {
        shell.getRelay().getRelayTcpSessionLog(new AsyncCallback<List<RelayTcpSessionRowGWTDTO>>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(List<RelayTcpSessionRowGWTDTO> result) {
                renderTcpLog(result);
            }
        });
    }

    private void renderTcpLog(List<RelayTcpSessionRowGWTDTO> rows) {
        tcpLogTable.clear();
        if (rows == null || rows.isEmpty()) {
            Label empty = new Label(text.noTcpSessions());
            empty.setStyleName("muted");
            tcpLogTable.add(empty);
            return;
        }
        FlexTable table = new FlexTable();
        table.setStyleName("users-table query-log");
        Tables.header(table, text.colTime(), text.colClient(), text.colHost(), text.colResult(), text.colElapsed());
        int row = 1;
        for (RelayTcpSessionRowGWTDTO session : rows) {
            table.setText(row, 0, text(session.getTime()));
            table.setText(row, 1, text(session.getClient()));
            table.setText(row, 2, text(session.getHostname()));
            table.setText(row, 3, text(session.getOutcome()));
            table.setText(row, 4, text(session.getElapsed()));
            row++;
        }
        CellCopy.install(table);
        tcpLogTable.add(table);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static int portOrZero(PlainIntegerBox box) {
        Integer value = box.getIntValue();
        return value == null ? 0 : value;
    }
}
