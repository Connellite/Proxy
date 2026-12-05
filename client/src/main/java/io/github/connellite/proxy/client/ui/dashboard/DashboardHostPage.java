package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.core.client.Callback;
import com.google.gwt.core.client.ScriptInjector;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.DashboardMessages;
import io.github.connellite.proxy.client.rpc.dto.DashboardHostGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.util.Formatters;
import io.github.connellite.proxy.client.util.Rpc;

/** Host rings and process cards shown above the dashboard tabs. */
public class DashboardHostPage extends Composite {

    private final AppShell shell;
    private final HostMetricGauge cpu = new HostMetricGauge();
    private final HostMetricGauge ram = new HostMetricGauge();
    private final HostMetricGauge swap = new HostMetricGauge();
    private final HostMetricGauge storage = new HostMetricGauge();
    private final Label proxyUptime = new Label();
    private final Label osUptime = new Label();
    private final Label load = new Label();
    private final Label rss = new Label();
    private final Label threads = new Label();
    private DashboardHostGWTDTO pending;

    public DashboardHostPage(AppShell shell) {
        this.shell = shell;
        FlowPanel root = new FlowPanel();
        root.setStyleName("host-metrics");
        FlowPanel gauges = new FlowPanel();
        gauges.setStyleName("host-gauges");
        gauges.add(cpu);
        gauges.add(ram);
        gauges.add(swap);
        gauges.add(storage);
        FlowPanel pills = new FlowPanel();
        pills.setStyleName("host-pills");
        DashboardMessages text = AppMessages.DASHBOARD;
        pills.add(pill(text.hostUptime(), proxyUptime, osUptime));
        pills.add(pill(text.hostLoad(), load));
        pills.add(pill(text.hostUsage(), rss, threads));
        root.add(gauges);
        root.add(pills);
        initWidget(root);
        loadChart();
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

    private void loadChart() {
        if (HostMetricGauge.libraryPresent()) {
            return;
        }
        ScriptInjector.fromUrl("/js/chart.umd.min.js")
                .setWindow(ScriptInjector.TOP_WINDOW)
                .setCallback(new Callback<Void, Exception>() {
                    @Override
                    public void onFailure(Exception reason) {
                    }

                    @Override
                    public void onSuccess(Void result) {
                        if (pending != null) {
                            apply(pending);
                        }
                    }
                })
                .inject();
    }

    private void apply(DashboardHostGWTDTO dto) {
        DashboardMessages text = AppMessages.DASHBOARD;
        String dash = AppMessages.COMMON.dash();
        if (dto == null || !dto.isAvailable()) {
            cpu.update(0, dash);
            ram.update(0, dash);
            swap.update(0, dash);
            storage.update(0, dash);
            proxyUptime.setText(dash);
            osUptime.setText(dash);
            load.setText(dash);
            rss.setText(dash);
            threads.setText(dash);
            return;
        }
        cpu.update(dto.getCpuPercent(), text.hostCpu(dto.getLogicalProcessors()));
        ram.update(percent(dto.getMemoryUsed(), dto.getMemoryTotal()),
                text.hostRam(Formatters.formatBytes(dto.getMemoryUsed()), Formatters.formatBytes(dto.getMemoryTotal())));
        swap.update(percent(dto.getSwapUsed(), dto.getSwapTotal()),
                text.hostSwap(Formatters.formatBytes(dto.getSwapUsed()), Formatters.formatBytes(dto.getSwapTotal())));
        storage.update(percent(dto.getDiskUsed(), dto.getDiskTotal()),
                text.hostStorage(Formatters.formatBytes(dto.getDiskUsed()), Formatters.formatBytes(dto.getDiskTotal())));
        proxyUptime.setText(text.hostProxy(Formatters.formatUptime(dto.getProcessUptimeMillis())));
        osUptime.setText(text.hostOs(Formatters.formatUptime(dto.getOsUptimeSeconds() * 1000L)));
        load.setText(loadAverage(dto.getLoad1()) + " | " + loadAverage(dto.getLoad5()) + " | " + loadAverage(dto.getLoad15()));
        rss.setText(text.hostRss(Formatters.formatBytes(dto.getProcessRss())));
        threads.setText(text.hostThreads(dto.getProcessThreads()));
    }

    private static FlowPanel pill(String title, Label... lines) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("host-pill");
        Label heading = new Label(title);
        heading.setStyleName("host-pill-title");
        panel.add(heading);
        for (Label line : lines) {
            line.setStyleName("host-pill-value");
            panel.add(line);
        }
        return panel;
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
