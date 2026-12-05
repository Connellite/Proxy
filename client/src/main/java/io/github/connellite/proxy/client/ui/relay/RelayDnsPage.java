package io.github.connellite.proxy.client.ui.relay;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;

import java.util.List;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.messages.RelayMessages;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.util.AutoRefresh;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

/** DNS, DoH, DoH3, DoT, and DoQ listeners. Each has its own allow list. */
public class RelayDnsPage extends Composite {

    private final AppShell shell;
    private final RelayMessages text = AppMessages.RELAY;
    private final CheckBox dnsEnabled = Forms.checkbox(text.enableDns());
    private final CheckBox dohEnabled = Forms.checkbox(text.enableDoh());
    private final CheckBox doh3Enabled = Forms.checkbox(text.enableDoh3());
    private final CheckBox dotEnabled = Forms.checkbox(text.enableDot());
    private final CheckBox doqEnabled = Forms.checkbox(text.enableDoq());
    private final BindHostList dnsBind = new BindHostList();
    private final BindHostList dohBind = new BindHostList();
    private final BindHostList doh3Bind = new BindHostList();
    private final BindHostList dotBind = new BindHostList();
    private final BindHostList doqBind = new BindHostList();
    private final PlainIntegerBox dnsPort = new PlainIntegerBox();
    private final PlainIntegerBox dohPort = new PlainIntegerBox();
    private final PlainIntegerBox doh3Port = new PlainIntegerBox();
    private final PlainIntegerBox dotPort = new PlainIntegerBox();
    private final PlainIntegerBox doqPort = new PlainIntegerBox();
    private final TextBox resolver = new TextBox();
    private final TextBox dnsAllowInput = new TextBox();
    private final TextBox dohAllowInput = new TextBox();
    private final TextBox doh3AllowInput = new TextBox();
    private final TextBox dotAllowInput = new TextBox();
    private final TextBox doqAllowInput = new TextBox();
    private final FlowPanel dnsAllowHost = new FlowPanel();
    private final FlowPanel dohAllowHost = new FlowPanel();
    private final FlowPanel doh3AllowHost = new FlowPanel();
    private final FlowPanel dotAllowHost = new FlowPanel();
    private final FlowPanel doqAllowHost = new FlowPanel();
    private final FlowPanel logTable = new FlowPanel();
    private final AllowCalls dnsAllows = new AllowCalls() {
        @Override
        public void save(String cidr, AsyncCallback<Void> callback) {
            shell.getRelay().saveRelayDnsAllow(cidr, callback);
        }

        @Override
        public void delete(long id, AsyncCallback<Void> callback) {
            shell.getRelay().deleteRelayDnsAllow(id, callback);
        }
    };
    private final AllowCalls dohAllows = new AllowCalls() {
        @Override
        public void save(String cidr, AsyncCallback<Void> callback) {
            shell.getRelay().saveRelayDohAllow(cidr, callback);
        }

        @Override
        public void delete(long id, AsyncCallback<Void> callback) {
            shell.getRelay().deleteRelayDohAllow(id, callback);
        }
    };
    private final AllowCalls doh3Allows = new AllowCalls() {
        @Override
        public void save(String cidr, AsyncCallback<Void> callback) {
            shell.getRelay().saveRelayDoh3Allow(cidr, callback);
        }

        @Override
        public void delete(long id, AsyncCallback<Void> callback) {
            shell.getRelay().deleteRelayDoh3Allow(id, callback);
        }
    };
    private final AllowCalls dotAllows = new AllowCalls() {
        @Override
        public void save(String cidr, AsyncCallback<Void> callback) {
            shell.getRelay().saveRelayDotAllow(cidr, callback);
        }

        @Override
        public void delete(long id, AsyncCallback<Void> callback) {
            shell.getRelay().deleteRelayDotAllow(id, callback);
        }
    };
    private final AllowCalls doqAllows = new AllowCalls() {
        @Override
        public void save(String cidr, AsyncCallback<Void> callback) {
            shell.getRelay().saveRelayDoqAllow(cidr, callback);
        }

        @Override
        public void delete(long id, AsyncCallback<Void> callback) {
            shell.getRelay().deleteRelayDoqAllow(id, callback);
        }
    };
    private RelayPageGWTDTO loaded;

    public RelayDnsPage(AppShell shell) {
        this.shell = shell;
        dnsPort.setMin(1);
        dnsPort.setMax(65535);
        dohPort.setMin(1);
        dohPort.setMax(65535);
        doh3Port.setMin(1);
        doh3Port.setMax(65535);
        dotPort.setMin(1);
        dotPort.setMax(65535);
        doqPort.setMin(1);
        doqPort.setMax(65535);

        FlowPanel root = new FlowPanel();
        FlowPanel addressPanel = new FlowPanel();
        addressPanel.setStyleName("panel form");
        addressPanel.add(new HTML(UiTemplates.HEADINGS.h2(text.thisServer())));
        addressPanel.add(Forms.field(text.resolver(), resolver, text.resolverHint()));
        root.add(addressPanel);

        root.add(listenerPanel(text.dns(), dnsEnabled, text.dnsBind(), dnsBind, text.dnsPort(), dnsPort,
                text.dnsHint(), dnsAllowHost, dnsAllowInput, dnsAllows));
        root.add(listenerPanel(text.doh(), dohEnabled, text.dohBind(), dohBind, text.dohPort(), dohPort,
                text.dohHint(), dohAllowHost, dohAllowInput, dohAllows));
        root.add(listenerPanel(text.doh3(), doh3Enabled, text.doh3Bind(), doh3Bind, text.doh3Port(), doh3Port,
                text.doh3Hint(), doh3AllowHost, doh3AllowInput, doh3Allows));
        root.add(listenerPanel(text.dot(), dotEnabled, text.dotBind(), dotBind, text.dotPort(), dotPort,
                text.dotHint(), dotAllowHost, dotAllowInput, dotAllows));
        root.add(listenerPanel(text.doq(), doqEnabled, text.doqBind(), doqBind, text.doqPort(), doqPort,
                text.doqHint(), doqAllowHost, doqAllowInput, doqAllows));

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

        FlowPanel logPanel = new FlowPanel();
        logPanel.setStyleName("panel form");
        FlowPanel logHeader = new FlowPanel();
        logHeader.setStyleName("row-between");
        logHeader.add(new HTML(UiTemplates.HEADINGS.h2(text.recentQueries())));
        AutoRefresh refresh = new AutoRefresh(new AutoRefresh.Callback() {
            @Override
            public void onRefresh() {
                loadLog();
            }
        });
        shell.attachRefresh(refresh);
        logHeader.add(refresh);
        logPanel.add(logHeader);
        logTable.setStyleName("table-wrap");
        logPanel.add(logTable);
        root.add(logPanel);
        initWidget(root);
    }

    public void refresh() {
        load();
        loadLog();
    }

    private FlowPanel listenerPanel(String title, CheckBox enabled, String bindLabel, BindHostList bind,
                                    String portLabel, PlainIntegerBox port, String hintText,
                                    FlowPanel allowHost, TextBox allowInput, AllowCalls allows) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(title)));
        panel.add(enabled);
        panel.add(Forms.twoCol(
                Forms.field(bindLabel, bind, AppMessages.COMMON.bindHint()),
                Forms.field(portLabel, port)));
        Label hint = new Label(hintText);
        hint.setStyleName("muted");
        panel.add(hint);
        panel.add(allowEditor(allowHost, allowInput, allows));
        return panel;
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
                dnsEnabled.setValue(result.isDnsEnabled());
                dnsBind.fill(result.getBindHostOptions(), result.getDnsBindHost());
                dohBind.fill(result.getBindHostOptions(), result.getDohBindHost());
                doh3Bind.fill(result.getBindHostOptions(), result.getDoh3BindHost());
                dotBind.fill(result.getBindHostOptions(), result.getDotBindHost());
                doqBind.fill(result.getBindHostOptions(), result.getDoqBindHost());
                dnsPort.setIntValue(result.getDnsPort());
                dohPort.setIntValue(result.getDohPort());
                doh3Port.setIntValue(result.getDoh3Port());
                dotPort.setIntValue(result.getDotPort());
                doqPort.setIntValue(result.getDoqPort());
                dohEnabled.setValue(result.isDohEnabled());
                doh3Enabled.setValue(result.isDoh3Enabled());
                dotEnabled.setValue(result.isDotEnabled());
                doqEnabled.setValue(result.isDoqEnabled());
                resolver.setText(result.getUpstreamResolver() == null ? "" : result.getUpstreamResolver());
                renderAllows(dnsAllowHost, result.getDnsAllows(), dnsAllows);
                renderAllows(dohAllowHost, result.getDohAllows(), dohAllows);
                renderAllows(doh3AllowHost, result.getDoh3Allows(), doh3Allows);
                renderAllows(dotAllowHost, result.getDotAllows(), dotAllows);
                renderAllows(doqAllowHost, result.getDoqAllows(), doqAllows);
            }
        });
    }

    private FlowPanel allowEditor(FlowPanel host, TextBox input, final AllowCalls allows) {
        FlowPanel box = new FlowPanel();
        Label title = new Label(text.allowedNetworks());
        title.getElement().getStyle().setProperty("fontWeight", "600");
        box.add(title);
        Label hint = new Label(text.allowedNetworksHint());
        hint.setStyleName("field-hint");
        box.add(hint);
        input.setWidth("100%");
        box.add(input);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                saveAllow(input, allows);
            }
        });
        box.add(Forms.formActions(add));
        host.setVisible(false);
        box.add(host);
        return box;
    }

    private void renderAllows(FlowPanel host, List<RelayAllowRowGWTDTO> rows, final AllowCalls allows) {
        host.clear();
        if (rows == null || rows.isEmpty()) {
            host.setStyleName("");
            host.setVisible(false);
            return;
        }
        host.setStyleName("table-wrap");
        host.setVisible(true);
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
                    deleteAllow(allow.getId(), allows);
                }
            });
            table.setWidget(row, 1, remove);
            row++;
        }
        CellCopy.install(table);
        host.add(table);
    }

    private void saveAllow(final TextBox input, AllowCalls allows) {
        AsyncCallback<Void> callback = new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                input.setText("");
                shell.showFlash(text.networkSaved(), true);
                load();
            }
        };
        allows.save(input.getText(), callback);
    }

    private void deleteAllow(Long id, AllowCalls allows) {
        if (id == null) {
            return;
        }
        AsyncCallback<Void> callback = new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(text.networkDeleted(), true);
                load();
            }
        };
        allows.delete(id, callback);
    }

    private void saveSettings() {
        if (loaded == null) {
            return;
        }
        loaded.setDnsEnabled(dnsEnabled.getValue());
        loaded.setDnsBindHost(dnsBind.selected());
        loaded.setDnsPort(portOrZero(dnsPort));
        loaded.setDohEnabled(dohEnabled.getValue());
        loaded.setDohBindHost(dohBind.selected());
        loaded.setDohPort(portOrZero(dohPort));
        loaded.setDoh3Enabled(doh3Enabled.getValue());
        loaded.setDoh3BindHost(doh3Bind.selected());
        loaded.setDoh3Port(portOrZero(doh3Port));
        loaded.setDotEnabled(dotEnabled.getValue());
        loaded.setDotBindHost(dotBind.selected());
        loaded.setDotPort(portOrZero(dotPort));
        loaded.setDoqEnabled(doqEnabled.getValue());
        loaded.setDoqBindHost(doqBind.selected());
        loaded.setDoqPort(portOrZero(doqPort));
        loaded.setUpstreamResolver(resolver.getText());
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

    private void loadLog() {
        shell.getRelay().getRelayQueryLog(new AsyncCallback<List<RelayQueryRowGWTDTO>>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(List<RelayQueryRowGWTDTO> result) {
                renderLog(result);
            }
        });
    }

    private void renderLog(List<RelayQueryRowGWTDTO> rows) {
        logTable.clear();
        if (rows == null || rows.isEmpty()) {
            Label empty = new Label(text.noQueries());
            empty.setStyleName("muted");
            logTable.add(empty);
            return;
        }
        FlexTable table = new FlexTable();
        table.setStyleName("users-table query-log");
        Tables.header(table,
                text.colTime(), text.colClient(), text.colProto(), text.colName(),
                text.colType(), text.colResult(), text.colAnswer(), text.colElapsed()
        );
        int row = 1;
        for (RelayQueryRowGWTDTO query : rows) {
            table.setText(row, 0, text(query.getTime()));
            table.setText(row, 1, text(query.getClient()));
            table.setText(row, 2, text(query.getProtocol()));
            table.setText(row, 3, text(query.getName()));
            table.setText(row, 4, text(query.getType()));
            table.setText(row, 5, text(query.getOutcome()));
            table.setText(row, 6, text(query.getAnswer()));
            table.setText(row, 7, text(query.getElapsed()));
            row++;
        }
        CellCopy.install(table);
        logTable.add(table);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static int portOrZero(PlainIntegerBox box) {
        Integer value = box.getIntValue();
        return value == null ? 0 : value;
    }

    private interface AllowCalls {
        void save(String cidr, AsyncCallback<Void> callback);

        void delete(long id, AsyncCallback<Void> callback);
    }
}
