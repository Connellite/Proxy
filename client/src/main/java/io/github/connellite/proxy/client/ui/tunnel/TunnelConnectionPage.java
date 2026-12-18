package io.github.connellite.proxy.client.ui.tunnel;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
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
import io.github.connellite.proxy.client.messages.TunnelMessages;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelForwardRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPeerRowGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.ArrayList;
import java.util.List;

/** Connection tab: this station, the relay client, forwards, dial allow, and saved peers. */
class TunnelConnectionPage extends Composite {

    private final AppShell shell;
    private final TunnelPage tunnel;
    private final TunnelMessages text = AppMessages.TUNNEL;

    private final HTML stationCode = new HTML();
    private final HTML stationPasswordHtml = new HTML();
    private final Button showPassword = new Button(text.show());
    private final PasswordTextBox newPassword = new PasswordTextBox();
    private String stationPassword = "";
    private boolean passwordShown;
    private final CheckBox clientEnabled = Forms.checkbox(text.connectToRelay());
    private final CheckBox clipboardEnabled = Forms.checkbox(text.clipboardEnabled());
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
    private final PasswordTextBox peerPassword = new PasswordTextBox();
    private final CheckBox peerAuto = Forms.checkbox(text.whenBoth());
    private FlexTable peerTable;
    private boolean rendering;

    TunnelConnectionPage(AppShell shell, TunnelPage tunnel) {
        this.shell = shell;
        this.tunnel = tunnel;
        forwardListenPort.setMin(1);
        forwardListenPort.setMax(65535);
        forwardTargetPort.setMin(1);
        forwardTargetPort.setMax(65535);
        forwardLabel.setMaxLength(256);
        forwardListenHost.setText("127.0.0.1");
        clientState.setStyleName("hint");
        incoming.setStyleName("hint");

        FlowPanel root = new FlowPanel();
        root.add(identityPanel());
        root.add(clientPanel());
        root.add(clipboardPanel());
        root.add(forwardsPanel());
        root.add(dialPanel());
        root.add(peersPanel());
        initWidget(root);
        CellCopy.installCode(stationCode);
        CellCopy.installCode(stationPasswordHtml);
    }

    void render(TunnelPageGWTDTO page) {
        rendering = true;
        code(stationCode, page.getStationUuid());
        stationPassword = page.getStationPassword() == null ? "" : page.getStationPassword();
        paintPassword();
        clientEnabled.setValue(page.isClientEnabled());
        clipboardEnabled.setValue(page.isClipboardEnabled(), false);
        clientServer.setText(page.getClientServer() == null ? "" : page.getClientServer());
        clientToken.setText(page.getClientToken() == null ? "" : page.getClientToken());
        clientFingerprint.setText(page.getClientFingerprint() == null ? "" : page.getClientFingerprint());
        applyLive(page);
        rendering = false;
    }

    void applyLive(TunnelPageGWTDTO page) {
        applyClientStatus(page);
        applyForwards(page.getForwards());
        applyDialAllows(page.getDialAllows());
        applyPeers(page.getPeers());
    }

    private FlowPanel identityPanel() {
        FlowPanel box = panel(text.thisStation());
        box.add(stationCode);
        FlowPanel secret = new FlowPanel();
        secret.add(stationPasswordHtml);
        showPassword.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                passwordShown = !passwordShown;
                paintPassword();
            }
        });
        secret.add(showPassword);
        box.add(Forms.field(text.password(), secret));
        newPassword.setMaxLength(128);
        box.add(Forms.field(text.newPassword(), newPassword));
        Button change = new Button(text.change());
        change.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().changeStationPassword(newPassword.getText(), new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        newPassword.setText("");
                        shell.showFlash(text.passwordChanged(), true);
                        tunnel.load();
                    }
                });
            }
        });
        box.add(Forms.formActions(change));
        return box;
    }

    private void paintPassword() {
        code(stationPasswordHtml, passwordShown ? stationPassword : mask(stationPassword));
        showPassword.setText(passwordShown ? text.hide() : text.show());
    }

    private static String mask(String password) {
        StringBuilder stars = new StringBuilder();
        int length = password == null ? 0 : password.length();
        for (int i = 0; i < length; i++) {
            stars.append('*');
        }
        return stars.toString();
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
                        clientToken.getText(), clientFingerprint.getText(), tunnel.reload(text.settingsSaved()));
            }
        });
        box.add(Forms.formActions(save));
        box.add(clientState);
        box.add(incoming);
        return box;
    }

    private FlowPanel clipboardPanel() {
        FlowPanel box = panel(text.clipboard());
        Label hint = new Label(text.clipboardHint());
        hint.setStyleName("field-hint clipboard-hint");
        box.add(hint);
        clipboardEnabled.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                if (rendering) {
                    return;
                }
                shell.getTunnel().saveClipboard(Boolean.TRUE.equals(event.getValue()), tunnel.reload(text.settingsSaved()));
            }
        });
        box.add(clipboardEnabled);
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
                                tunnel.load();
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
                        tunnel.load();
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
        peerPassword.setMaxLength(128);
        box.add(Forms.field(text.password(), peerPassword));
        box.add(peerAuto);
        Button add = new Button(AppMessages.COMMON.add());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getTunnel().savePeer(peerUuid.getText(), peerPassword.getText(), peerAuto.getValue(), new AsyncCallback<Void>() {
                    @Override
                    public void onFailure(Throwable caught) {
                        Rpc.showFailure(caught);
                    }

                    @Override
                    public void onSuccess(Void result) {
                        peerUuid.setText("");
                        peerPassword.setText("");
                        peerAuto.setValue(false);
                        shell.showFlash(text.peerSaved(), true);
                        tunnel.load();
                    }
                });
            }
        });
        box.add(Forms.formActions(add));
        return box;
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
                    shell.getTunnel().deleteForward(forward.getId(), tunnel.reload(text.forwardDeleted()));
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
                    shell.getTunnel().deleteDialAllow(allow.getId(), tunnel.reload(text.dialDeleted()));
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
                    shell.getTunnel().setPeerAuto(peer.getUuid(), event.getValue(), tunnel.reload(text.peerSaved()));
                }
            });
            table.setWidget(row, 1, auto);
            table.setText(row, 2, peer.getState() == null ? "" : peer.getState());
            Button connect = new Button(text.connect());
            connect.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().connectPeer(peer.getUuid(), tunnel.reload(text.peerConnecting()));
                }
            });
            table.setWidget(row, 3, connect);
            Button remove = new Button(AppMessages.COMMON.delete());
            remove.addClickHandler(new ClickHandler() {
                @Override
                public void onClick(ClickEvent event) {
                    shell.getTunnel().deletePeer(peer.getId(), tunnel.reload(text.peerDeleted()));
                }
            });
            table.setWidget(row, 4, remove);
            row++;
        }
        CellCopy.install(table);
        peerHost.add(table);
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

    private static String endpoint(String host, int port) {
        return (host == null ? "" : host) + ":" + port;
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
