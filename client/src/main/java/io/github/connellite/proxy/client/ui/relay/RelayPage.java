package io.github.connellite.proxy.client.ui.relay;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.RelayMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;

/** DNS, TCP relay and published sites shell. DNS is shown until another tab is opened. */
public class RelayPage extends Composite {

    private final RelayMessages text = AppMessages.RELAY;
    private final RelayDnsPage dnsPage;
    private final RelayTcpPage relayPage;
    private final RelaySitesPage sitesPage;
    private final Anchor dnsTab = new Anchor(text.tabDns());
    private final Anchor relayTab = new Anchor(text.tabRelay());
    private final Anchor sitesTab = new Anchor(AppMessages.SITES.tabSites());

    public RelayPage(AppShell shell) {
        dnsPage = new RelayDnsPage(shell);
        relayPage = new RelayTcpPage(shell);
        sitesPage = new RelaySitesPage(shell);

        FlowPanel root = new FlowPanel();
        root.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        root.add(hint);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        dnsTab.setHref("#");
        relayTab.setHref("#");
        sitesTab.setHref("#");
        dnsTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showDns();
            }
        });
        relayTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showRelay();
            }
        });
        sitesTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showSites();
            }
        });
        tabs.add(dnsTab);
        tabs.add(relayTab);
        tabs.add(sitesTab);

        root.add(tabs);
        root.add(dnsPage);
        root.add(relayPage);
        root.add(sitesPage);
        initWidget(root);
        showDns();
    }

    private void showDns() {
        dnsPage.setVisible(true);
        relayPage.setVisible(false);
        sitesPage.setVisible(false);
        dnsTab.setStyleName("dash-tab active");
        relayTab.setStyleName("dash-tab");
        sitesTab.setStyleName("dash-tab");
        dnsPage.refresh();
    }

    private void showRelay() {
        dnsPage.setVisible(false);
        relayPage.setVisible(true);
        sitesPage.setVisible(false);
        dnsTab.setStyleName("dash-tab");
        relayTab.setStyleName("dash-tab active");
        sitesTab.setStyleName("dash-tab");
        relayPage.refresh();
    }

    private void showSites() {
        dnsPage.setVisible(false);
        relayPage.setVisible(false);
        sitesPage.setVisible(true);
        dnsTab.setStyleName("dash-tab");
        relayTab.setStyleName("dash-tab");
        sitesTab.setStyleName("dash-tab active");
        sitesPage.refresh();
    }
}
