package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.core.client.JavaScriptObject;
import com.google.gwt.dom.client.Element;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;

/** One doughnut ring: percent in the centre, caption under the canvas. */
public class HostMetricGauge extends Composite {

    private static final int SIZE = 132;

    private final Canvas canvas = Canvas.createIfSupported();
    private final Label value = new Label();
    private final Label caption = new Label();
    private JavaScriptObject chart;

    public HostMetricGauge() {
        FlowPanel root = new FlowPanel();
        root.setStyleName("host-gauge");
        FlowPanel ring = new FlowPanel();
        ring.setStyleName("host-gauge-ring");
        if (canvas != null) {
            canvas.setCoordinateSpaceWidth(SIZE);
            canvas.setCoordinateSpaceHeight(SIZE);
            canvas.setPixelSize(SIZE, SIZE);
            ring.add(canvas);
        }
        value.setStyleName("host-gauge-value");
        ring.add(value);
        caption.setStyleName("host-gauge-caption muted");
        root.add(ring);
        root.add(caption);
        initWidget(root);
    }

    static boolean libraryPresent() {
        return chartPresent();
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

    private static String percentText(double percent) {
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
}
