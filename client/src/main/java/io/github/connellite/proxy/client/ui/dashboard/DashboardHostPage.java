package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.canvas.dom.client.CssColor;
import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ListBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.DashboardMessages;
import io.github.connellite.proxy.client.rpc.dto.DashboardHostGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.Formatters;
import io.github.connellite.proxy.client.util.Rpc;

import java.util.List;

/** Host rings and process cards shown above the dashboard tabs. */
public class DashboardHostPage extends Composite {

    private final AppShell shell;
    private final MetricGauge cpu = new MetricGauge();
    private final MetricGauge ram = new MetricGauge();
    private final MetricGauge swap = new MetricGauge();
    private final MetricGauge storage = new MetricGauge();
    private final Label inodes = new Label();
    private final MetricGauge network = new MetricGauge();
    private final ListBox adapters = new ListBox();
    private boolean fillingAdapters;
    private final Label proxyUptime = new Label();
    private final Label osUptime = new Label();
    private final Label load = new Label();
    private final Label rss = new Label();
    private final Label threads = new Label();
    private DashboardHostGWTDTO pending;

    public DashboardHostPage(AppShell shell) {
        this.shell = shell;
        FlowPanel root = new FlowPanel();
        root.setStyleName("metrics");
        DashboardMessages text = AppMessages.DASHBOARD;
        root.add(new HTML(UiTemplates.HEADINGS.h2(text.sectionSystem())));
        FlowPanel gauges = new FlowPanel();
        gauges.setStyleName("gauges");
        gauges.add(cpu);
        gauges.add(ram);
        gauges.add(swap);
        FlowPanel storageCell = new FlowPanel();
        storageCell.setStyleName("gauge");
        storageCell.add(storage);
        inodes.setVisible(false);
        inodes.setStyleName("gauge-caption muted");
        storageCell.add(inodes);
        gauges.add(storageCell);
        FlowPanel networkCell = new FlowPanel();
        networkCell.setStyleName("gauge");
        networkCell.add(network);
        adapters.setStyleName("gauge-select");
        adapters.addChangeHandler(new ChangeHandler() {
            @Override
            public void onChange(ChangeEvent event) {
                if (fillingAdapters) {
                    return;
                }
                saveAdapter(adapters.getValue(adapters.getSelectedIndex()));
            }
        });
        networkCell.add(adapters);
        gauges.add(networkCell);
        FlowPanel pills = new FlowPanel();
        pills.setStyleName("pills");
        pills.add(pill(text.hostUptime(), proxyUptime, osUptime));
        pills.add(pill(text.hostLoad(), load));
        pills.add(pill(text.hostUsage(), rss, threads));
        root.add(gauges);
        root.add(pills);
        initWidget(root);
        MetricGauge.whenReady(new Runnable() {
            @Override
            public void run() {
                if (pending != null) {
                    apply(pending);
                }
            }
        });
        
        shell.getDashboard().isLinux(new AsyncCallback<Boolean>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Boolean linux) {
                inodes.setVisible(linux != null && linux);
            }
        });
    }

    public void refresh() {
        shell.getDashboard().getDashboardHost(new AsyncCallback<DashboardHostGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DashboardHostGWTDTO dto) {
                pending = dto;
                apply(dto);
            }
        });
    }

    private void apply(DashboardHostGWTDTO dto) {
        DashboardMessages text = AppMessages.DASHBOARD;
        cpu.updateParts(dto.getCpuPercent(), text.hostCpu(dto.getLogicalProcessors()),
                new MetricGauge.Part(text.hostCpuUser(), dto.getCpuUserPercent(), CssColor.make("#3b82f6")),
                new MetricGauge.Part(text.hostCpuSystem(), dto.getCpuSystemPercent(), CssColor.make("#a855f7")),
                new MetricGauge.Part(text.hostCpuIowait(), dto.getCpuIowaitPercent(), CssColor.make("#eab308")),
                new MetricGauge.Part(text.hostCpuSteal(), dto.getCpuStealPercent(), CssColor.make("#ef4444")),
                new MetricGauge.Part(text.hostCpuIdle(), dto.getCpuIdlePercent(), CssColor.make("#22c55e")));
        ram.update(percent(dto.getMemoryUsed(), dto.getMemoryTotal()),
                text.hostRam(Formatters.formatBytes(dto.getMemoryUsed()), Formatters.formatBytes(dto.getMemoryTotal())));
        swap.update(percent(dto.getSwapUsed(), dto.getSwapTotal()),
                text.hostSwap(Formatters.formatBytes(dto.getSwapUsed()), Formatters.formatBytes(dto.getSwapTotal())));
        storage.update(percent(dto.getDiskUsed(), dto.getDiskTotal()),
                text.hostStorage(Formatters.formatBytes(dto.getDiskUsed()), Formatters.formatBytes(dto.getDiskTotal())));
        inodes.setText(inodeText(text, dto.getInodesFreePercent()));
        network.update(dto.getNetworkPercent(), text.hostNetwork(Formatters.formatRate(dto.getNetworkBytesPerSecond())));
        fillAdapters(dto);
        proxyUptime.setText(text.hostProxy(Formatters.formatUptime(dto.getProcessUptimeMillis())));
        osUptime.setText(text.hostOs(Formatters.formatUptime(dto.getOsUptimeSeconds() * 1000L)));
        load.setText(loadAverage(dto.getLoad1()) + " | " + loadAverage(dto.getLoad5()) + " | " + loadAverage(dto.getLoad15()));
        rss.setText(text.hostRss(Formatters.formatBytes(dto.getProcessRss())));
        threads.setText(text.hostThreads(dto.getProcessThreads()));
    }

    private void fillAdapters(DashboardHostGWTDTO dto) {
        fillingAdapters = true;
        adapters.clear();
        List<String> names = dto.getNetworkNames();
        List<String> labels = dto.getNetworkLabels();
        if (names == null || names.isEmpty()) {
            adapters.addItem(AppMessages.COMMON.dash(), "");
            fillingAdapters = false;
            return;
        }
        for (int i = 0; i < names.size(); i++) {
            String label = labels != null && i < labels.size() ? labels.get(i) : names.get(i);
            adapters.addItem(label, names.get(i));
        }
        String selected = dto.getSelectedNetworkInterface();
        for (int i = 0; i < adapters.getItemCount(); i++) {
            if (adapters.getValue(i).equals(selected)) {
                adapters.setSelectedIndex(i);
                break;
            }
        }
        fillingAdapters = false;
    }

    private void saveAdapter(String name) {
        shell.getDashboard().saveNetworkInterface(name, new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                refresh();
            }
        });
    }

    private static FlowPanel pill(String title, Label... lines) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("pill");
        Label heading = new Label(title);
        heading.setStyleName("pill-title");
        panel.add(heading);
        for (Label line : lines) {
            line.setStyleName("pill-value");
            panel.add(line);
        }
        return panel;
    }

    private static String inodeText(DashboardMessages text, double percent) {
        if (percent < 0 || Double.isNaN(percent)) {
            return AppMessages.COMMON.dash();
        }
        return text.hostInodes(MetricGauge.percentText(Math.min(100, percent)));
    }

    private static double percent(long used, long total) {
        if (total <= 0 || used <= 0) {
            return 0;
        }
        return Math.min(100, used * 100.0 / total);
    }

    private static String loadAverage(double value) {
        if (value < 0 || Double.isNaN(value)) {
            return AppMessages.COMMON.dash();
        }
        long scaled = Math.round(value * 100.0);
        long whole = scaled / 100;
        long frac = Math.abs(scaled % 100);
        String fraction = frac < 10 ? "0" + frac : Long.toString(frac);
        return whole + "." + fraction;
    }
}
