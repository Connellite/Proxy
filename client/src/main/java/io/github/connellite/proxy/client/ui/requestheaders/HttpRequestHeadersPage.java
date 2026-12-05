package io.github.connellite.proxy.client.ui.requestheaders;

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.event.dom.client.KeyDownHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.RequestHeadersMessages;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

public class HttpRequestHeadersPage extends Composite {

    private final AppShell shell;
    private final FlowPanel tableHost = new FlowPanel();
    private final TextBox nameInput = new TextBox();
    private final TextBox valueInput = new TextBox();

    public HttpRequestHeadersPage(AppShell shell) {
        this.shell = shell;

        FlowPanel root = new FlowPanel();
        FlowPanel header = new FlowPanel();
        header.setStyleName("row-between");
        RequestHeadersMessages text = AppMessages.REQUEST_HEADERS_MESSAGES;
        header.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));

        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        tableHost.setStyleName("table-wrap");

        nameInput.getElement().setAttribute("placeholder", text.namePlaceholder());
        nameInput.setWidth("100%");
        valueInput.getElement().setAttribute("placeholder", text.valuePlaceholder());
        valueInput.setWidth("100%");
        KeyDownHandler enter = new KeyDownHandler() {
            @Override
            public void onKeyDown(KeyDownEvent event) {
                if (event.getNativeKeyCode() == KeyCodes.KEY_ENTER) {
                    addHeader();
                }
            }
        };
        nameInput.addKeyDownHandler(enter);
        valueInput.addKeyDownHandler(enter);

        root.add(header);
        root.add(hint);
        root.add(tableHost);
        initWidget(root);
        load();
    }

    private void load() {
        shell.getRequestHeaders().getHttpRequestHeaders(new AsyncCallback<>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(HttpRequestHeadersPageGWTDTO result) {
                render(result);
            }
        });
    }

    private void render(HttpRequestHeadersPageGWTDTO page) {
        tableHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table request-headers-table");

        RequestHeadersMessages text = AppMessages.REQUEST_HEADERS_MESSAGES;
        Tables.header(table, text.colName(), text.colValue(), text.colAction());

        int row = 1;
        if (page.getHeaders() != null) {
            for (final HttpRequestHeaderRowGWTDTO header : page.getHeaders()) {
                table.setText(row, 0, header.getName() == null ? "" : header.getName());
                table.getCellFormatter().addStyleName(row, 0, "cell-ellipsis");
                table.setText(row, 1, header.getValue() == null ? "" : header.getValue());
                table.getCellFormatter().addStyleName(row, 1, "cell-ellipsis");
                table.setWidget(row, 2, minusButton(header));
                row++;
            }
        }

        table.setWidget(row, 0, nameInput);
        table.setWidget(row, 1, valueInput);
        table.setWidget(row, 2, plusButton());

        CellCopy.install(table);
        tableHost.add(table);
        nameInput.setFocus(true);
    }

    private FlowPanel plusButton() {
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button add = new Button("+");
        add.setStyleName("btn-icon success");
        add.setTitle(AppMessages.REQUEST_HEADERS_MESSAGES.addHeader());
        add.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                addHeader();
            }
        });
        actions.add(add);
        return actions;
    }

    private FlowPanel minusButton(final HttpRequestHeaderRowGWTDTO header) {
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button remove = new Button("−");
        remove.setStyleName("btn-icon danger-fill");
        remove.setTitle(AppMessages.REQUEST_HEADERS_MESSAGES.removeHeader(header.getName()));
        remove.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getRequestHeaders().deleteHttpRequestHeader(header.getId(), voidReload(AppMessages.REQUEST_HEADERS_MESSAGES.removed(header.getName())));
            }
        });
        actions.add(remove);
        return actions;
    }

    private void addHeader() {
        final String name = nameInput.getText() == null ? "" : nameInput.getText().trim();
        if (name.isEmpty()) {
            shell.showFlash(AppMessages.REQUEST_HEADERS_MESSAGES.enterName(), false);
            return;
        }
        final String value = valueInput.getText() == null ? "" : valueInput.getText().trim();
        shell.getRequestHeaders().addHttpRequestHeader(name, value, new AsyncCallback<>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(Void result) {
                nameInput.setText("");
                valueInput.setText("");
                shell.showFlash(AppMessages.REQUEST_HEADERS_MESSAGES.added(name), true);
                load();
            }
        });
    }

    private AsyncCallback<Void> voidReload(final String okMessage) {
        return new AsyncCallback<>() {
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
}
