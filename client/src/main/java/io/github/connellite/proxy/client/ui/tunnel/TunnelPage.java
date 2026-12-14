package io.github.connellite.proxy.client.ui.tunnel;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.TunnelMessages;
import io.github.connellite.proxy.client.rpc.dto.TunnelPageGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.AutoRefresh;
import io.github.connellite.proxy.client.util.Rpc;

/** Relay and connection tabs. The relay tab is shown until another tab is opened. */
public class TunnelPage extends Composite {

    private final AppShell shell;
    private final TunnelMessages text = AppMessages.TUNNEL;
    private final TunnelRelayPage relayPage;
    private final TunnelConnectionPage connectionPage;
    private final Anchor relayTab = new Anchor(text.tabRelay());
    private final Anchor connectionTab = new Anchor(text.tabConnection());
    private boolean refreshing;

    public TunnelPage(AppShell shell) {
        this.shell = shell;
        relayPage = new TunnelRelayPage(shell, this);
        connectionPage = new TunnelConnectionPage(shell, this);

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        AutoRefresh refresh = new AutoRefresh(new AutoRefresh.Callback() {
            @Override
            public void onRefresh() {
                refreshLive();
            }
        });
        shell.attachRefresh(refresh);
        header.add(refresh);
        root.add(header);
        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        root.add(hint);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        relayTab.setHref("#");
        connectionTab.setHref("#");
        relayTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showRelay();
            }
        });
        connectionTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showConnection();
            }
        });
        tabs.add(relayTab);
        tabs.add(connectionTab);
        root.add(tabs);
        root.add(relayPage);
        root.add(connectionPage);
        initWidget(root);
        showRelay();
        load();
    }

    void load() {
        shell.getTunnel().getTunnelPage(new AsyncCallback<TunnelPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(TunnelPageGWTDTO result) {
                render(result);
            }
        });
    }

    AsyncCallback<Void> reload(final String okMessage) {
        return new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(okMessage, true);
                load();
            }
        };
    }

    private void refreshLive() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        shell.getTunnel().getTunnelPage(new AsyncCallback<TunnelPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                refreshing = false;
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(TunnelPageGWTDTO result) {
                refreshing = false;
                applyLive(result);
            }
        });
    }

    private void render(TunnelPageGWTDTO page) {
        relayPage.render(page);
        connectionPage.render(page);
    }

    private void applyLive(TunnelPageGWTDTO page) {
        relayPage.applyLive(page);
        connectionPage.applyLive(page);
    }

    private void showRelay() {
        relayPage.setVisible(true);
        connectionPage.setVisible(false);
        relayTab.setStyleName("dash-tab active");
        connectionTab.setStyleName("dash-tab");
    }

    private void showConnection() {
        relayPage.setVisible(false);
        connectionPage.setVisible(true);
        relayTab.setStyleName("dash-tab");
        connectionTab.setStyleName("dash-tab active");
    }
}
