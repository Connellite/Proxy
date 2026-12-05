package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.DashboardMessages;
import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.Formatters;
import io.github.connellite.proxy.client.util.Rpc;

/** JVM rings and cards shown under the system metrics. */
public class DashboardJvmPage extends Composite {

    private final AppShell shell;
    private final MetricGauge heap = new MetricGauge();
    private final MetricGauge nonHeap = new MetricGauge();
    private final MetricGauge metaspace = new MetricGauge();
    private final MetricGauge direct = new MetricGauge();
    private final Label uptime = new Label();
    private final Label live = new Label();
    private final Label daemon = new Label();
    private final Label peak = new Label();
    private final Label gc = new Label();
    private final Label classes = new Label();
    private DashboardJvmGWTDTO pending;

    public DashboardJvmPage(AppShell shell) {
        this.shell = shell;
        FlowPanel root = new FlowPanel();
        root.setStyleName("metrics");
        DashboardMessages text = AppMessages.DASHBOARD;
        root.add(new HTML(UiTemplates.HEADINGS.h2(text.sectionJvm())));
        FlowPanel gauges = new FlowPanel();
        gauges.setStyleName("gauges");
        gauges.add(heap);
        gauges.add(nonHeap);
        gauges.add(metaspace);
        gauges.add(direct);
        FlowPanel pills = new FlowPanel();
        pills.setStyleName("pills");
        pills.add(pill(text.jvmUptime(), uptime));
        pills.add(pill(text.jvmThreads(), live, daemon, peak));
        pills.add(pill(text.jvmGc(), gc, classes));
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
    }

    public void refresh() {
        shell.getDashboard().getDashboardJvm(new AsyncCallback<DashboardJvmGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DashboardJvmGWTDTO dto) {
                pending = dto;
                apply(dto);
            }
        });
    }

    private void apply(DashboardJvmGWTDTO dto) {
        DashboardMessages text = AppMessages.DASHBOARD;
        String dash = AppMessages.COMMON.dash();
        if (dto == null || !dto.isAvailable()) {
            heap.update(0, dash);
            nonHeap.update(0, dash);
            metaspace.update(0, dash);
            direct.update(0, dash);
            uptime.setText(dash);
            live.setText(dash);
            daemon.setText(dash);
            peak.setText(dash);
            gc.setText(dash);
            classes.setText(dash);
            return;
        }
        long heapTotal = dto.getHeapMax() > 0 ? dto.getHeapMax() : dto.getHeapCommitted();
        heap.update(percent(dto.getHeapUsed(), heapTotal),
                text.jvmHeap(Formatters.formatBytes(dto.getHeapUsed()), Formatters.formatBytes(heapTotal)));
        nonHeap.update(percent(dto.getNonHeapUsed(), dto.getNonHeapCommitted()),
                text.jvmNonHeap(Formatters.formatBytes(dto.getNonHeapUsed()),
                        Formatters.formatBytes(dto.getNonHeapCommitted())));
        if (dto.isMetaspacePresent()) {
            metaspace.update(percent(dto.getMetaspaceUsed(), dto.getMetaspaceCommitted()),
                    text.jvmMetaspace(Formatters.formatBytes(dto.getMetaspaceUsed()),
                            Formatters.formatBytes(dto.getMetaspaceCommitted())));
        } else {
            metaspace.update(0, dash);
        }
        if (dto.isDirectPresent()) {
            direct.update(percent(dto.getDirectUsed(), dto.getDirectCapacity()),
                    text.jvmDirect(Formatters.formatBytes(dto.getDirectUsed()),
                            Formatters.formatBytes(dto.getDirectCapacity())));
        } else {
            direct.update(0, dash);
        }
        uptime.setText(text.jvmUptimeValue(Formatters.formatUptime(dto.getUptimeMillis())));
        live.setText(text.jvmThreadsLive(dto.getThreadCount()));
        daemon.setText(text.jvmThreadsDaemon(dto.getDaemonThreadCount()));
        peak.setText(text.jvmThreadsPeak(dto.getPeakThreadCount()));
        gc.setText(text.jvmGcLine(String.valueOf(dto.getGcCount()), gcTime(dto.getGcTimeMillis())));
        classes.setText(text.jvmClasses(String.valueOf(dto.getLoadedClassCount()),
                String.valueOf(dto.getUnloadedClassCount())));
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

    private static double percent(long used, long total) {
        if (total <= 0 || used <= 0) {
            return 0;
        }
        return Math.min(100, used * 100.0 / total);
    }

    private static String gcTime(long millis) {
        if (millis < 1000) {
            return millis + " ms";
        }
        return Formatters.formatUptime(millis);
    }
}
