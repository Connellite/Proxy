package io.github.connellite.proxy.client.util.picker;

import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyUpEvent;
import com.google.gwt.event.dom.client.KeyUpHandler;
import com.google.gwt.event.logical.shared.OpenEvent;
import com.google.gwt.event.logical.shared.OpenHandler;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.PopupPanel;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.Tree;
import com.google.gwt.user.client.ui.TreeItem;
import com.google.gwt.user.client.ui.Widget;
import io.github.connellite.proxy.client.messages.AppMessages;

/**
 * Modal tree dialog: glass, a header with the title and a close button, a search box, a body for the
 * tree and a footer for the buttons. Escape clears the search, or closes the dialog when it is empty.
 */
public abstract class AbstractPickerDialog extends PopupPanel {

    protected final Tree tree = new Tree();
    private final TextBox searchBox = new TextBox();
    private final FlowPanel body = new FlowPanel();
    private final FlowPanel footer = new FlowPanel();

    protected AbstractPickerDialog(String titleText) {
        super(false, true);
        setStyleName("dir-picker");
        setGlassEnabled(true);
        setGlassStyleName("dir-picker-glass");

        FlowPanel header = new FlowPanel();
        header.setStyleName("dir-picker-header");
        Label title = new Label(titleText);
        title.setStyleName("dir-picker-title");
        Button close = new Button("\u00d7");
        close.setStyleName("dir-picker-close");
        close.setTitle(AppMessages.COMMON.close());
        close.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                hide();
            }
        });
        header.add(title);
        header.add(close);

        searchBox.setStyleName("dir-picker-search");
        searchBox.getElement().setAttribute("placeholder", AppMessages.COMMON.search());
        searchBox.getElement().setAttribute("spellcheck", "false");
        searchBox.addKeyUpHandler(new KeyUpHandler() {
            @Override
            public void onKeyUp(KeyUpEvent event) {
                applySearch();
            }
        });

        tree.addStyleName("dir-tree");
        tree.addOpenHandler(new OpenHandler<TreeItem>() {
            @Override
            public void onOpen(OpenEvent<TreeItem> event) {
                applySearch();
            }
        });

        body.setStyleName("dir-picker-body");
        body.add(searchBox);
        footer.setStyleName("dir-picker-footer");

        FlowPanel root = new FlowPanel();
        root.add(header);
        root.add(body);
        root.add(footer);
        setWidget(root);
    }

    /** Adds a widget under the search box; subclasses add the tree here too. */
    protected void addToBody(Widget widget) {
        body.add(widget);
    }

    protected void addToFooter(Widget widget) {
        footer.add(widget);
    }

    /** Text matched by the search box. Defaults to the visible text of the item. */
    protected String itemSearchText(TreeItem item) {
        Widget widget = item.getWidget();
        return widget != null ? widget.getElement().getInnerText() : item.getText();
    }

    /** Re-applies the current search, e.g. after a branch finished loading. */
    protected void applySearch() {
        String query = searchBox.getText().trim().toLowerCase();
        for (int i = 0; i < tree.getItemCount(); i++) {
            filter(tree.getItem(i), query, false);
        }
    }

    /**
     * Scrolls only the tree box (not the page) so the row sits near the top third.
     */
    protected void scrollIntoView(TreeItem item) {
        Element box = tree.getElement();
        int top = item.getAbsoluteTop() - box.getAbsoluteTop() + box.getScrollTop();
        box.setScrollTop(Math.max(0, top - box.getClientHeight() / 3));
    }

    @Override
    protected void onPreviewNativeEvent(Event.NativePreviewEvent event) {
        super.onPreviewNativeEvent(event);
        NativeEvent nativeEvent = event.getNativeEvent();
        if (event.getTypeInt() != Event.ONKEYDOWN || nativeEvent.getKeyCode() != KeyCodes.KEY_ESCAPE) {
            return;
        }
        nativeEvent.preventDefault();
        event.cancel();
        if (!searchBox.getText().isEmpty()) {
            searchBox.setText("");
            applySearch();
        } else {
            hide();
        }
    }

    /** Returns true when the item or one of its visible descendants matches. */
    private boolean filter(TreeItem item, String query, boolean ancestorMatched) {
        if (query.isEmpty()) {
            item.setVisible(true);
            for (int i = 0; i < item.getChildCount(); i++) {
                filter(item.getChild(i), query, true);
            }
            return true;
        }
        String text = itemSearchText(item);
        boolean self = text != null && text.toLowerCase().contains(query);
        boolean descendant = false;
        if (item.getState()) {
            for (int i = 0; i < item.getChildCount(); i++) {
                descendant |= filter(item.getChild(i), query, ancestorMatched || self);
            }
        }
        item.setVisible(self || ancestorMatched || descendant);
        return self || descendant;
    }
}
