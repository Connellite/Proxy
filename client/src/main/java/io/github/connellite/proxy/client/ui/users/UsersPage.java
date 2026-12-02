package io.github.connellite.proxy.client.ui.users;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.user.client.ui.Anchor;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.UsersMessages;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;

/**
 * Users section: the account list and the directory (AD / Kerberos) settings as tabs.
 */
public class UsersPage extends Composite {

    private final Anchor accountsTab = new Anchor(AppMessages.USERS.tabAccounts());
    private final Anchor directoryTab = new Anchor(AppMessages.USERS.tabDirectory());
    private final UsersAccountsPage accountsPage;
    private final UsersDirectoryPage directoryPage;

    public UsersPage(AppShell shell) {
        UsersMessages text = AppMessages.USERS;
        accountsPage = new UsersAccountsPage(shell);
        directoryPage = new UsersDirectoryPage(shell);

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        root.add(header);

        FlowPanel tabs = new FlowPanel();
        tabs.setStyleName("dash-tabs");
        accountsTab.setHref("#");
        directoryTab.setHref("#");
        accountsTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showAccounts();
            }
        });
        directoryTab.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                event.preventDefault();
                showDirectory();
            }
        });
        tabs.add(accountsTab);
        tabs.add(directoryTab);
        root.add(tabs);
        root.add(accountsPage);
        root.add(directoryPage);
        initWidget(root);
        showAccounts();
    }

    private void showAccounts() {
        accountsPage.setVisible(true);
        directoryPage.setVisible(false);
        accountsTab.setStyleName("dash-tab active");
        directoryTab.setStyleName("dash-tab");
    }

    private void showDirectory() {
        accountsPage.setVisible(false);
        directoryPage.setVisible(true);
        accountsTab.setStyleName("dash-tab");
        directoryTab.setStyleName("dash-tab active");
        directoryPage.load();
    }
}
