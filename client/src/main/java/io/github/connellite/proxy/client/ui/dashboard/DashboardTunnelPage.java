package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.CommonMessages;
import io.github.connellite.proxy.client.messages.DashboardMessages;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelPeerRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TunnelStationRowGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

import java.util.List;

/** Relay and station cards for the Dashboard Tunnel tab. */
public class DashboardTunnelPage extends Composite {

    private final AppShell shell;
    private final FlowPanel stats = new FlowPanel();
    private final FlowPanel stations = new FlowPanel();

    public DashboardTunnelPage(AppShell shell) {
        this.shell = shell;
        FlowPanel root = new FlowPanel();
        stats.setStyleName("grid stats");

        FlowPanel list = new FlowPanel();
        list.setStyleName("panel");
        list.add(new HTML(UiTemplates.HEADINGS.h2(AppMessages.DASHBOARD.sectionTunnel())));
        list.add(stations);

        root.add(stats);
        root.add(list);
        initWidget(root);
    }

    public void refresh() {
        shell.getTunnel().getTunnelPage(new AsyncCallback<TunnelPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(TunnelPageGWTDTO dto) {
                render(dto);
            }
        });
    }

    private void render(TunnelPageGWTDTO dto) {
        DashboardMessages text = AppMessages.DASHBOARD;
        CommonMessages common = AppMessages.COMMON;
        String stopped = common.stopped();
        String up = common.up();
        String down = common.down();
        int online = onlineCount(dto.getStations());
        int total = dto.getStations() == null ? 0 : dto.getStations().size();
        stats.clear();
        DashboardStats.addStat(stats, text.statRelay(),
                dto.isRelayRunning() ? dto.getRelayBindHost() + ":" + dto.getRelayPort() : stopped,
                dto.isRelayRunning() ? up : down);
        DashboardStats.addStat(stats, text.statTunnelClient(),
                dto.isClientConnected() ? blank(dto.getClientServer()) : stopped,
                dto.isClientConnected() ? up : down);
        DashboardStats.addStat(stats, text.statStations(),
                common.ratio(String.valueOf(online), String.valueOf(total)), null);
        DashboardStats.addStat(stats, text.statPeers(),
                String.valueOf(dto.getPeers() == null ? 0 : dto.getPeers().size()), null);
        DashboardStats.addStat(stats, text.statBridge(), bridge(dto.getPeers()), null);
        DashboardStats.addStat(stats, text.statIncoming(), blank(dto.getIncomingPeer()), null);
        renderStations(dto.getStations());
    }

    private void renderStations(List<TunnelStationRowGWTDTO> rows) {
        stations.clear();
        if (rows == null || rows.isEmpty()) {
            return;
        }
        stations.setStyleName("table-wrap");
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, AppMessages.TUNNEL.code(), AppMessages.TUNNEL.state());
        int row = 1;
        for (TunnelStationRowGWTDTO station : rows) {
            table.setText(row, 0, station.getUuid());
            table.setText(row, 1, station.isOnline() ? AppMessages.TUNNEL.online() : AppMessages.TUNNEL.offline());
            row++;
        }
        CellCopy.install(table);
        stations.add(table);
    }

    private static int onlineCount(List<TunnelStationRowGWTDTO> rows) {
        int count = 0;
        if (rows == null) {
            return 0;
        }
        for (TunnelStationRowGWTDTO station : rows) {
            if (station.isOnline()) {
                count++;
            }
        }
        return count;
    }

    private static String bridge(List<TunnelPeerRowGWTDTO> peers) {
        if (peers == null) {
            return "—";
        }
        for (TunnelPeerRowGWTDTO peer : peers) {
            if (peer.getState() != null && !peer.getState().isEmpty()) {
                return peer.getState();
            }
        }
        return "—";
    }

    private static String blank(String value) {
        return value == null || value.isEmpty() ? "—" : value;
    }
}
