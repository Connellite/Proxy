package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.canvas.dom.client.CssColor;
import com.google.gwt.core.client.Callback;
import com.google.gwt.core.client.GWT;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.core.client.JsArrayNumber;
import com.google.gwt.core.client.JsArrayString;
import com.google.gwt.core.client.ScriptInjector;
import com.google.gwt.dom.client.Element;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import lombok.AllArgsConstructor;

import java.util.ArrayList;

/** One doughnut ring: percent in the centre, caption under the canvas. */
public class MetricGauge extends Composite {

    private static final int SIZE = 132;
    private static final ArrayList<Runnable> CHART_WAITERS = new ArrayList<>();
    private static boolean chartLoading;

    private final Canvas canvas = Canvas.createIfSupported();
    private final Label value = new Label();
    private final Label caption = new Label();
    private JavaScriptObject chart;

    public MetricGauge() {
        FlowPanel root = new FlowPanel();
        root.setStyleName("gauge");
        FlowPanel ring = new FlowPanel();
        ring.setStyleName("gauge-ring");
        if (canvas != null) {
            canvas.setCoordinateSpaceWidth(SIZE);
            canvas.setCoordinateSpaceHeight(SIZE);
            canvas.setPixelSize(SIZE, SIZE);
            ring.add(canvas);
        }
        value.setStyleName("gauge-value");
        ring.add(value);
        caption.setStyleName("gauge-caption muted");
        root.add(ring);
        root.add(caption);
        initWidget(root);
    }

    /** Runs {@code ready} once Chart.js is in the window. A second caller waits on the same load. */
    static void whenReady(final Runnable ready) {
        if (chartPresent()) {
            ready.run();
            return;
        }
        CHART_WAITERS.add(ready);
        if (chartLoading) {
            return;
        }
        chartLoading = true;
        ScriptInjector.fromUrl(GWT.getHostPageBaseURL() + "js/chart.umd.min.js")
                .setWindow(ScriptInjector.TOP_WINDOW)
                .setCallback(new Callback<Void, Exception>() {
                    @Override
                    public void onFailure(Exception reason) {
                        chartLoading = false;
                    }

                    @Override
                    public void onSuccess(Void result) {
                        chartLoading = false;
                        for (Runnable chartWaiter : CHART_WAITERS) {
                            chartWaiter.run();
                        }
                        CHART_WAITERS.clear();
                    }
                })
                .inject();
    }

    public void update(double percent, String text) {
        double clamped = percent;
        if (clamped < 0) {
            clamped = 0;
        } else if (clamped > 100) {
            clamped = 100;
        }
        value.setText(percentText(clamped));
        caption.setText(text);
        if (canvas == null || !chartPresent()) {
            return;
        }
        if (chart == null) {
            chart = createChart(canvas.getElement(), clamped);
        } else {
            setData(chart, clamped);
        }
    }

    /**
     * Coloured slices. A part at or below zero is left out, so a counter the host always reports as
     * zero draws no arc. With nothing left, the ring is the track colour and the tooltip stays off.
     */
    public void updateParts(double centerPercent, String text, Part... parts) {
        double clamped = centerPercent;
        if (clamped < 0) {
            clamped = 0;
        } else if (clamped > 100) {
            clamped = 100;
        }
        value.setText(percentText(clamped));
        caption.setText(text);
        if (canvas == null || !chartPresent()) {
            return;
        }
        JsArrayString labels = JavaScriptObject.createArray().cast();
        JsArrayNumber values = JavaScriptObject.createArray().cast();
        JsArrayString colors = JavaScriptObject.createArray().cast();
        if (parts != null) {
            for (Part part : parts) {
                if (part == null || part.percent <= 0) {
                    continue;
                }
                labels.push(part.name + " " + percentText(Math.min(100, part.percent)));
                values.push(part.percent);
                colors.push(part.color.value());
            }
        }
        boolean tips = values.length() > 0;
        if (!tips) {
            labels.push("");
            values.push(100);
            colors.push(lineColor());
        }
        if (chart == null) {
            chart = createPartsChart(canvas.getElement(), labels, values, colors);
        } else {
            setParts(chart, labels, values, colors);
        }
    }

    static String percentText(double percent) {
        long scaled = Math.round(percent * 10.0);
        long whole = scaled / 10;
        long frac = Math.abs(scaled % 10);
        if (frac == 0) {
            return whole + "%";
        }
        return whole + "." + frac + "%";
    }

    private static native boolean chartPresent() /*-{
        return typeof $wnd.Chart === "function";
    }-*/;

    private static native JavaScriptObject createChart(Element canvas, double percent) /*-{
        var style = $wnd.getComputedStyle($doc.documentElement);
        var accent = (style.getPropertyValue("--accent") || "#0f6b5c").replace(/^\s+|\s+$/g, "");
        var track = (style.getPropertyValue("--line") || "#ddd5c8").replace(/^\s+|\s+$/g, "");
        var rest = 100 - percent;
        if (rest < 0) {
            rest = 0;
        }
        return new $wnd.Chart(canvas, {
            type: "doughnut",
            data: {
                datasets: [{
                    data: [percent, rest],
                    backgroundColor: [accent, track],
                    borderWidth: 0
                }]
            },
            options: {
                cutout: "70%",
                responsive: false,
                animation: false,
                plugins: {
                    legend: {display: false},
                    tooltip: {enabled: false}
                }
            }
        });
    }-*/;

    private static native void setData(JavaScriptObject chart, double percent) /*-{
        var rest = 100 - percent;
        if (rest < 0) {
            rest = 0;
        }
        chart.data.datasets[0].data[0] = percent;
        chart.data.datasets[0].data[1] = rest;
        chart.update();
    }-*/;

    private static native String lineColor() /*-{
        var style = $wnd.getComputedStyle($doc.documentElement);
        return (style.getPropertyValue("--line") || "#ddd5c8").replace(/^\s+|\s+$/g, "");
    }-*/;

    private static native JavaScriptObject createPartsChart(Element canvas, JsArrayString labels, JsArrayNumber values,
                                                            JsArrayString colors) /*-{
        return new $wnd.Chart(canvas, {
            type: "doughnut",
            data: {
                labels: labels,
                datasets: [{
                    data: values,
                    backgroundColor: colors,
                    borderWidth: 0
                }]
            },
            options: {
                cutout: "70%",
                responsive: false,
                animation: false,
                interaction: {mode: "point", intersect: true},
                plugins: {
                    legend: {display: false},
                    tooltip: {
                        enabled: false,
                        external: function(context) {
                            var el = $doc.getElementById("gauge-tip");
                            if (!el) {
                                el = $doc.createElement("div");
                                el.id = "gauge-tip";
                                el.className = "gauge-tip";
                                $doc.body.appendChild(el);
                            }
                            var tip = context.tooltip;
                            var text = "";
                            if (tip && tip.dataPoints && tip.dataPoints.length) {
                                var point = tip.dataPoints[0];
                                var names = context.chart.data.labels;
                                if (names && names[point.dataIndex]) {
                                    text = names[point.dataIndex];
                                }
                            }
                            if (!tip || tip.opacity === 0 || !text) {
                                el.style.opacity = "0";
                                return;
                            }
                            el.textContent = text;
                            var rect = context.chart.canvas.getBoundingClientRect();
                            el.style.left = (rect.left + tip.caretX) + "px";
                            el.style.top = (rect.top + tip.caretY) + "px";
                            el.style.opacity = "1";
                        }
                    }
                }
            }
        });
    }-*/;

    private static native void setParts(JavaScriptObject chart, JsArrayString labels, JsArrayNumber values,
                                        JsArrayString colors) /*-{
        chart.data.labels = labels;
        chart.data.datasets[0].data = values;
        chart.data.datasets[0].backgroundColor = colors;
        chart.update();
    }-*/;

    /**
     * One named slice of a coloured ring.
     */
    @AllArgsConstructor
    public static final class Part {
        public final String name;
        public final double percent;
        public final CssColor color;
    }
}
