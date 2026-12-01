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

/** DNS and TCP relay shell. DNS is shown until the relay tab is opened. */
public class RelayPage extends Composite {

    private final RelayMessages text = AppMessages.RELAY;
    private final RelayDnsPage dnsPage;
    private final RelayTcpPage relayPage;
    private final Anchor dnsTab = new Anchor(text.tabDns());
    private final Anchor relayTab = new Anchor(text.tabRelay());

    public RelayPage(AppShell shell) {
        dnsPage = new RelayDnsPage(shell);
        relayPage = new RelayTcpPage(shell);

        FlowPanel root = new FlowPanel();
        root.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        root.add(hint);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        dnsTab.setHref("#");
        relayTab.setHref("#");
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
        tabs.add(dnsTab);
        tabs.add(relayTab);

        root.add(tabs);
        root.add(dnsPage);
        root.add(relayPage);
        initWidget(root);
        showDns();
    }

    private void showDns() {
        dnsPage.setVisible(true);
        relayPage.setVisible(false);
        dnsTab.setStyleName("dash-tab active");
        relayTab.setStyleName("dash-tab");
        dnsPage.refresh();
    }

    private void showRelay() {
        dnsPage.setVisible(false);
        relayPage.setVisible(true);
        dnsTab.setStyleName("dash-tab");
        relayTab.setStyleName("dash-tab active");
        relayPage.refresh();
    }
}
