package io.github.connellite.proxy.client.ui.upstream;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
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
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.UpstreamMessages;
import io.github.connellite.proxy.client.rpc.dto.ClientHelloSplitModeGWT;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyRowGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.EnumListBox;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.List;

public class UpstreamProxiesPage extends Composite {

    private final AppShell shell;
    private final FlowPanel tableHost = new FlowPanel();
    private final Label status = new Label();
    private final PlainIntegerBox outboundTtl = new PlainIntegerBox();
    private final CheckBox tunnelSplit = Forms.checkbox(AppMessages.UPSTREAM.clientHelloSplitTunnel());
    private final EnumListBox<ClientHelloSplitModeGWT> tunnelMode = splitModeBox();
    private final PlainIntegerBox tunnelPosition = new PlainIntegerBox();
    private final CheckBox upstreamSplit = Forms.checkbox(AppMessages.UPSTREAM.clientHelloSplitUpstream());
    private final EnumListBox<ClientHelloSplitModeGWT> upstreamMode = splitModeBox();
    private final PlainIntegerBox upstreamPosition = new PlainIntegerBox();
    private final CheckBox httpHeaderMangle = Forms.checkbox(AppMessages.UPSTREAM.httpHeaderMangle());
    private final ListBox outboundInterface = new ListBox();
    private final CheckBox outboundInterfaceDns = Forms.checkbox(AppMessages.UPSTREAM.outboundInterfaceDns());
    private final TextBox outboundInterfaceDnsServer = new TextBox();
    private static final Templates TEMPLATES = GWT.create(Templates.class);

    interface Templates extends SafeHtmlTemplates {
        @Template("<span class=\"badge ok\">{0}</span>")
        SafeHtml ok(String text);

        @Template("<span class=\"badge muted\">{0}</span>")
        SafeHtml muted(String text);
    }

    public UpstreamProxiesPage(AppShell shell) {
        this.shell = shell;

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        UpstreamMessages text = AppMessages.UPSTREAM;
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));

        FlowPanel actions = new FlowPanel();
        actions.setStyleName("row-actions");
        Button clear = new Button(text.useDirect());
        clear.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getUpstream().clearUpstreamProxySelection(voidReload(text.usingDirect()));
            }
        });
        Button create = new Button(text.addUpstream());
        create.setStyleName("primary");
        create.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.showUpstreamForm(null);
            }
        });
        actions.add(clear);
        actions.add(create);
        header.add(actions);

        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        status.setStyleName("hint");
        tableHost.setStyleName("table-wrap");

        outboundTtl.setMin(0);
        outboundTtl.setMax(255);
        wireSplit(tunnelSplit, tunnelMode, tunnelPosition);
        wireSplit(upstreamSplit, upstreamMode, upstreamPosition);

        root.add(header);
        root.add(hint);
        root.add(status);
        root.add(tableHost);
        root.add(ttlPanel(text));
        root.add(interfacePanel(text));
        root.add(splitPanel(text.clientHelloSplitTunnel(), text.clientHelloSplitTunnelHint(),
                tunnelSplit, tunnelMode, tunnelPosition));
        root.add(splitPanel(text.clientHelloSplitUpstream(), text.clientHelloSplitUpstreamHint(),
                upstreamSplit, upstreamMode, upstreamPosition));
        root.add(httpHeaderManglePanel(text));
        Button save = new Button(text.saveOutbound());
        save.setStyleName("primary");
        save.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getUpstream().saveOutboundSettings(collectOutbound(), voidReload(AppMessages.UPSTREAM.outboundSaved()));
            }
        });
        FlowPanel saveRow = Forms.formActions(save);
        saveRow.addStyleName("settings-save");
        root.add(saveRow);
        initWidget(root);
        load();
    }

    private FlowPanel ttlPanel(UpstreamMessages text) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(text.outboundTtl())));
        panel.add(outboundTtl);
        Label ttlHint = new Label(text.outboundTtlHint());
        ttlHint.setStyleName("field-hint");
        panel.add(ttlHint);
        return panel;
    }

    private FlowPanel interfacePanel(UpstreamMessages text) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(text.outboundInterface())));
        outboundInterface.addChangeHandler(new ChangeHandler() {
            @Override
            public void onChange(ChangeEvent event) {
                updateInterfaceFields();
            }
        });
        panel.add(Forms.field(text.outboundInterface(), outboundInterface, text.outboundInterfaceHint()));
        outboundInterfaceDns.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                updateInterfaceFields();
            }
        });
        panel.add(outboundInterfaceDns);
        Label dnsHint = new Label(text.outboundInterfaceDnsHint());
        dnsHint.setStyleName("muted");
        panel.add(dnsHint);
        panel.add(Forms.field(text.outboundInterfaceDnsServer(), outboundInterfaceDnsServer));
        return panel;
    }

    private void updateInterfaceFields() {
        boolean selected = outboundInterface.getSelectedIndex() > 0
                && !outboundInterface.getValue(outboundInterface.getSelectedIndex()).isEmpty();
        outboundInterfaceDns.setEnabled(selected);
        if (!selected) {
            outboundInterfaceDns.setValue(false);
        }
        outboundInterfaceDnsServer.setEnabled(selected && outboundInterfaceDns.getValue());
    }

    private void fillInterfaces(OutboundSettingsGWTDTO outbound) {
        outboundInterface.clear();
        outboundInterface.addItem(AppMessages.UPSTREAM.outboundInterfaceSystem(), "");
        List<String> names = outbound.getInterfaceNames();
        List<String> labels = outbound.getInterfaceLabels();
        String selected = outbound.getOutboundInterface() == null ? "" : outbound.getOutboundInterface().trim();
        boolean found = selected.isEmpty();
        if (names != null) {
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                if (name == null || name.isEmpty()) {
                    continue;
                }
                String label = labels != null && i < labels.size() && labels.get(i) != null && !labels.get(i).isEmpty()
                        ? labels.get(i)
                        : name;
                outboundInterface.addItem(label, name);
                if (name.equals(selected)) {
                    found = true;
                }
            }
        }
        if (!found) {
            outboundInterface.addItem(selected, selected);
        }
        for (int i = 0; i < outboundInterface.getItemCount(); i++) {
            if (outboundInterface.getValue(i).equals(selected)) {
                outboundInterface.setSelectedIndex(i);
                return;
            }
        }
    }

    private FlowPanel splitPanel(String title, String hint, CheckBox enabled,
                                 EnumListBox<ClientHelloSplitModeGWT> mode, PlainIntegerBox position) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(title)));
        panel.add(enabled);
        Label splitHint = new Label(hint);
        splitHint.setStyleName("muted");
        splitHint.getElement().getStyle().setProperty("marginBottom", "0.9rem");
        panel.add(splitHint);
        UpstreamMessages text = AppMessages.UPSTREAM;
        panel.add(Forms.twoCol(
                Forms.field(text.clientHelloSplitMode(), mode),
                Forms.field(text.clientHelloSplitPosition(), position, text.clientHelloSplitPositionHint())));
        return panel;
    }

    private FlowPanel httpHeaderManglePanel(UpstreamMessages text) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        panel.add(new HTML(UiTemplates.HEADINGS.h2(text.httpHeaderMangle())));
        panel.add(httpHeaderMangle);
        Label mangleHint = new Label(text.httpHeaderMangleHint());
        mangleHint.setStyleName("muted");
        panel.add(mangleHint);
        return panel;
    }

    private void renderOutbound(OutboundSettingsGWTDTO outbound) {
        if (outbound == null) {
            outbound = new OutboundSettingsGWTDTO();
        }
        outboundTtl.setIntValue(outbound.getOutboundTtl());
        tunnelSplit.setValue(outbound.isClientHelloSplitTunnelEnabled());
        tunnelMode.select(outbound.getClientHelloSplitTunnelMode());
        tunnelPosition.setIntValue(outbound.getClientHelloSplitTunnelPosition());
        upstreamSplit.setValue(outbound.isClientHelloSplitUpstreamEnabled());
        upstreamMode.select(outbound.getClientHelloSplitUpstreamMode());
        upstreamPosition.setIntValue(outbound.getClientHelloSplitUpstreamPosition());
        httpHeaderMangle.setValue(outbound.isHttpHeaderMangleEnabled());
        fillInterfaces(outbound);
        outboundInterfaceDns.setValue(outbound.isOutboundInterfaceDns());
        outboundInterfaceDnsServer.setText(outbound.getOutboundInterfaceDnsServer() == null
                ? "1.1.1.1"
                : outbound.getOutboundInterfaceDnsServer());
        updateInterfaceFields();
        updateSplitFields(tunnelSplit, tunnelMode, tunnelPosition);
        updateSplitFields(upstreamSplit, upstreamMode, upstreamPosition);
    }

    private OutboundSettingsGWTDTO collectOutbound() {
        OutboundSettingsGWTDTO dto = new OutboundSettingsGWTDTO();
        Integer ttl = outboundTtl.getIntValue();
        dto.setOutboundTtl(ttl == null ? 0 : ttl);
        dto.setClientHelloSplitTunnelEnabled(tunnelSplit.getValue());
        dto.setClientHelloSplitTunnelMode(tunnelMode.selected());
        dto.setClientHelloSplitTunnelPosition(positionOf(tunnelPosition));
        dto.setClientHelloSplitUpstreamEnabled(upstreamSplit.getValue());
        dto.setClientHelloSplitUpstreamMode(upstreamMode.selected());
        dto.setClientHelloSplitUpstreamPosition(positionOf(upstreamPosition));
        dto.setHttpHeaderMangleEnabled(httpHeaderMangle.getValue());
        int interfaceIndex = outboundInterface.getSelectedIndex();
        dto.setOutboundInterface(interfaceIndex < 0 ? "" : outboundInterface.getValue(interfaceIndex));
        dto.setOutboundInterfaceDns(outboundInterfaceDns.getValue());
        dto.setOutboundInterfaceDnsServer(outboundInterfaceDnsServer.getText());
        return dto;
    }

    private static int positionOf(PlainIntegerBox position) {
        Integer value = position.getIntValue();
        return value == null ? 1 : value;
    }

    private void wireSplit(final CheckBox enabled, final EnumListBox<ClientHelloSplitModeGWT> mode,
                           final PlainIntegerBox position) {
        position.setMin(1);
        position.setMax(1500);
        mode.addChangeHandler(new ChangeHandler() {
            @Override
            public void onChange(ChangeEvent event) {
                updateSplitFields(enabled, mode, position);
            }
        });
        enabled.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                updateSplitFields(enabled, mode, position);
            }
        });
    }

    private static void updateSplitFields(CheckBox enabled, EnumListBox<ClientHelloSplitModeGWT> mode,
                                          PlainIntegerBox position) {
        boolean on = enabled.getValue();
        mode.setEnabled(on);
        position.setEnabled(on && mode.selected() == ClientHelloSplitModeGWT.FIXED);
    }

    private static EnumListBox<ClientHelloSplitModeGWT> splitModeBox() {
        return new EnumListBox<>(ClientHelloSplitModeGWT.values(),
                new EnumListBox.Labels<ClientHelloSplitModeGWT>() {
                    @Override
                    public String label(ClientHelloSplitModeGWT value) {
                        return AppMessages.splitMode(value);
                    }
                });
    }

    private void load() {
        shell.getUpstream().getUpstreamProxies(new AsyncCallback<>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(UpstreamProxiesPageGWTDTO result) {
                render(result);
                renderOutbound(result.getOutbound());
            }
        });
    }

    private void render(UpstreamProxiesPageGWTDTO page) {
        UpstreamMessages text = AppMessages.UPSTREAM;
        if (page.getSelectedId() == 0L) {
            status.setText(text.activeDirect());
        } else {
            String selectedName = "";
            if (page.getProxies() != null) {
                for (UpstreamProxyRowGWTDTO row : page.getProxies()) {
                    if (row.isSelected()) {
                        selectedName = row.getName();
                        break;
                    }
                }
            }
            status.setText(text.activeNamed(selectedName));
        }

        tableHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table,
                text.colName(), text.colType(), text.colEndpoint(), text.colAuth(), text.colStatus(), text.colActions());

        int row = 1;
        if (page.getProxies() != null) {
            for (final UpstreamProxyRowGWTDTO proxy : page.getProxies()) {
                table.setText(row, 0, nullToEmpty(proxy.getName()));
                table.getCellFormatter().addStyleName(row, 0, "cell-ellipsis");
                table.setText(row, 1, AppMessages.upstreamType(proxy.getType()));
                table.setText(row, 2, nullToEmpty(proxy.getHost()) + ":" + proxy.getPort());
                table.getCellFormatter().addStyleName(row, 2, "num");
                table.setHTML(row, 3, proxy.isAuthEnabled()
                        ? TEMPLATES.ok(AppMessages.COMMON.yes())
                        : TEMPLATES.muted(AppMessages.COMMON.no()));
                table.setHTML(row, 4, proxy.isSelected()
                        ? TEMPLATES.ok(text.selected())
                        : TEMPLATES.muted(text.idle()));
                table.setWidget(row, 5, actionsFor(proxy));
                row++;
            }
        }

        if (row == 1) {
            table.setText(1, 0, text.noProxies());
            table.getFlexCellFormatter().setColSpan(1, 0, 6);
            table.getCellFormatter().setStyleName(1, 0, "empty");
        }

        CellCopy.install(table);
        tableHost.add(table);
    }

    private FlowPanel actionsFor(final UpstreamProxyRowGWTDTO proxy) {
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");

        if (!proxy.isSelected()) {
            Button select = new Button(AppMessages.COMMON.select());
            select.setStyleName("primary");
            select.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getUpstream().selectUpstreamProxy(proxy.getId(),
                            voidReload(AppMessages.UPSTREAM.upstreamSelected(proxy.getName())));
                }
            });
            actions.add(select);
        }

        Button edit = new Button(AppMessages.COMMON.edit());
        edit.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.showUpstreamForm(proxy.getId());
            }
        });

        Button delete = new Button(AppMessages.COMMON.delete());
        delete.setStyleName("danger");
        delete.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                if (Window.confirm(AppMessages.UPSTREAM.deleteConfirm(proxy.getName()))) {
                    shell.getUpstream().deleteUpstreamProxy(proxy.getId(), voidReload(AppMessages.UPSTREAM.deleted()));
                }
            }
        });

        actions.add(edit);
        actions.add(delete);
        return actions;
    }

    private AsyncCallback<Void> voidReload(final String okMessage) {
        return new AsyncCallback<>() {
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

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
