package io.github.connellite.proxy.client.ui.dashboard;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.DashboardMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.AutoRefresh;
import io.github.connellite.proxy.client.util.Rpc;

/** Dashboard shell: system metrics, JVM metrics, then Proxy, DNS and Tunnel tabs. */
public class DashboardPage extends Composite {

    private final DashboardHostPage hostPage;
    private DashboardJvmPage jvmPage;
    private final DashboardProxyPage proxyPage;
    private final DashboardDnsPage dnsPage;
    private final DashboardTunnelPage tunnelPage;
    private final DashboardMessages text = AppMessages.DASHBOARD;
    private final Anchor proxyTab = new Anchor(text.tabProxy());
    private final Anchor dnsTab = new Anchor(text.tabDns());
    private final Anchor tunnelTab = new Anchor(text.tabTunnel());

    public DashboardPage(AppShell shell) {
        hostPage = new DashboardHostPage(shell);
        proxyPage = new DashboardProxyPage(shell);
        dnsPage = new DashboardDnsPage(shell);
        tunnelPage = new DashboardTunnelPage(shell);

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        AutoRefresh refresh = new AutoRefresh(new AutoRefresh.Callback() {
            @Override
            public void onRefresh() {
                load();
            }
        });
        shell.attachRefresh(refresh);
        header.add(refresh);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        proxyTab.setHref("#");
        dnsTab.setHref("#");
        tunnelTab.setHref("#");
        proxyTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showProxy();
            }
        });
        dnsTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showDns();
            }
        });
        tunnelTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showTunnel();
            }
        });
        tabs.add(proxyTab);
        tabs.add(dnsTab);
        tabs.add(tunnelTab);

        root.add(header);
        root.add(hostPage);
        root.add(tabs);
        root.add(proxyPage);
        root.add(dnsPage);
        root.add(tunnelPage);
        initWidget(root);

        showProxy();
        load();

        shell.getDashboard().isNativeImage(new AsyncCallback<Boolean>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Boolean nativeImage) {
                if (nativeImage != null && nativeImage) {
                    return;
                }
                jvmPage = new DashboardJvmPage(shell);
                root.insert(jvmPage, root.getWidgetIndex(tabs));
                jvmPage.refresh();
            }
        });
    }

    private void load() {
        hostPage.refresh();
        if (jvmPage != null) jvmPage.refresh();
        proxyPage.refresh();
        dnsPage.refresh();
        tunnelPage.refresh();
    }

    private void showProxy() {
        proxyPage.setVisible(true);
        dnsPage.setVisible(false);
        tunnelPage.setVisible(false);
        proxyTab.setStyleName("dash-tab active");
        dnsTab.setStyleName("dash-tab");
        tunnelTab.setStyleName("dash-tab");
    }

    private void showDns() {
        proxyPage.setVisible(false);
        dnsPage.setVisible(true);
        tunnelPage.setVisible(false);
        proxyTab.setStyleName("dash-tab");
        dnsTab.setStyleName("dash-tab active");
        tunnelTab.setStyleName("dash-tab");
    }

    private void showTunnel() {
        proxyPage.setVisible(false);
        dnsPage.setVisible(false);
        tunnelPage.setVisible(true);
        proxyTab.setStyleName("dash-tab");
        dnsTab.setStyleName("dash-tab");
        tunnelTab.setStyleName("dash-tab active");
    }
}
