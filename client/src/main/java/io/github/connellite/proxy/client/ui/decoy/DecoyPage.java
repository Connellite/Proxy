package io.github.connellite.proxy.client.ui.decoy;

import com.google.gwt.core.client.GWT;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.event.logical.shared.ValueChangeHandler;
import com.google.gwt.user.client.rpc.AsyncCallback;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FileUpload;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.FormPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.DecoyMessages;
import io.github.connellite.proxy.client.rpc.dto.DecoyFileGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DecoyPageGWTDTO;
import io.github.connellite.proxy.client.ui.AppShell;
import io.github.connellite.proxy.client.ui.UiTemplates;
import io.github.connellite.proxy.client.util.CellCopy;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.Rpc;
import io.github.connellite.proxy.client.util.Tables;

public class DecoyPage extends Composite {

    private final AppShell shell;
    private final DecoyMessages text = AppMessages.DECOY;
    private final CheckBox enabled = Forms.checkbox(text.enable());
    private final TextBox title = new TextBox();
    private final FileUpload pageUpload = new FileUpload();
    private final FileUpload faviconUpload = new FileUpload();
    private final FlowPanel tableHost = new FlowPanel();
    private final FlowPanel imageHost = new FlowPanel();
    private final Label faviconStatus = new Label();
    private final Button removeFavicon = new Button(text.removeFavicon());

    public DecoyPage(AppShell shell) {
        this.shell = shell;
        title.setWidth("100%");

        FlowPanel root = new FlowPanel();
        root.add(new HTML(UiTemplates.HEADINGS.h1(text.title())));
        Label hint = new Label(text.hint());
        hint.setStyleName("hint");
        root.add(hint);

        FlowPanel settings = new FlowPanel();
        settings.setStyleName("panel form");
        enabled.addValueChangeHandler(new ValueChangeHandler<Boolean>() {
            @Override
            public void onValueChange(ValueChangeEvent<Boolean> event) {
                save(Boolean.TRUE.equals(event.getValue()), title.getText(), text.saved());
            }
        });
        settings.add(enabled);
        settings.add(Forms.field(text.pageTitle(), title, text.pageTitleHint()));
        Button saveTitle = new Button(text.saveTitle());
        saveTitle.setStyleName("primary");
        saveTitle.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                save(Boolean.TRUE.equals(enabled.getValue()), title.getText(), text.saved());
            }
        });
        settings.add(Forms.formActions(saveTitle));
        root.add(settings);

        root.add(uploadPanel(text.markdown(), text.markdownHint(), pageUpload, ".md,.html,text/markdown,text/html",
                GWT.getHostPageBaseURL() + "proxyAdmin/rpc/decoy-upload"));

        Label pagesHint = new Label(text.pagesHint());
        pagesHint.setStyleName("hint");
        root.add(pagesHint);
        tableHost.setStyleName("table-wrap");
        root.add(tableHost);

        root.add(uploadPanel(text.images(), text.imagesHint(), new FileUpload(),
                ".png,.jpg,.jpeg,.gif,.webp,.svg,image/png,image/jpeg,image/gif,image/webp,image/svg+xml",
                GWT.getHostPageBaseURL() + "proxyAdmin/rpc/decoy-image-upload"));
        imageHost.setStyleName("table-wrap");
        root.add(imageHost);

        root.add(uploadPanel(text.favicon(), text.faviconHint(), faviconUpload,
                ".ico,.png,.svg,.gif,.jpg,.jpeg,.webp,image/*",
                GWT.getHostPageBaseURL() + "proxyAdmin/rpc/decoy-favicon-upload"));
        faviconStatus.setStyleName("hint");
        root.add(faviconStatus);
        removeFavicon.setStyleName("button");
        removeFavicon.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getDecoy().deleteDecoyFavicon(reloaded(text.removedFavicon()));
            }
        });
        root.add(Forms.formActions(removeFavicon));

        initWidget(root);
        load();
    }

    private FlowPanel uploadPanel(String caption, String hint, final FileUpload upload, String accept, String action) {
        FlowPanel panel = new FlowPanel();
        panel.setStyleName("panel form");
        final FormPanel form = new FormPanel();
        form.setEncoding(FormPanel.ENCODING_MULTIPART);
        form.setMethod(FormPanel.METHOD_POST);
        form.setAction(action);
        upload.setName("file");
        upload.getElement().setAttribute("accept", accept);
        FlowPanel fields = new FlowPanel();
        fields.add(upload);
        form.setWidget(fields);
        form.addSubmitHandler(new FormPanel.SubmitHandler() {
            @Override
            public void onSubmit(FormPanel.SubmitEvent event) {
                if (upload.getFilename() == null || upload.getFilename().isEmpty()) {
                    event.cancel();
                    shell.showFlash(text.chooseFile(), false);
                }
            }
        });
        form.addSubmitCompleteHandler(new FormPanel.SubmitCompleteHandler() {
            @Override
            public void onSubmitComplete(FormPanel.SubmitCompleteEvent event) {
                String body = plain(event.getResults());
                if ("ok".equals(body)) {
                    shell.showFlash(text.uploaded(fileName(upload.getFilename())), true);
                    load();
                } else {
                    shell.showFlash(body.isEmpty() ? text.chooseFile() : body, false);
                }
            }
        });
        Button uploadButton = new Button(text.upload());
        uploadButton.setStyleName("primary");
        uploadButton.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                form.getElement().setAttribute("method", "post");
                form.getElement().setAttribute("enctype", FormPanel.ENCODING_MULTIPART);
                form.getElement().setAttribute("encoding", FormPanel.ENCODING_MULTIPART);
                form.submit();
            }
        });
        panel.add(Forms.field(caption, form, hint));
        panel.add(Forms.formActions(uploadButton));
        return panel;
    }

    private void load() {
        shell.getDecoy().getDecoy(new AsyncCallback<DecoyPageGWTDTO>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
            }

            @Override
            public void onSuccess(DecoyPageGWTDTO result) {
                render(result);
            }
        });
    }

    private void render(DecoyPageGWTDTO page) {
        enabled.setValue(page.isEnabled());
        title.setText(page.getTitle() == null ? "" : page.getTitle());
        renderPages(page);
        renderImages(page);
        if (page.isFaviconPresent()) {
            faviconStatus.setText(text.faviconPresent(
                    page.getFaviconName() == null ? "" : page.getFaviconName(),
                    bytes(page.getFaviconSize()),
                    page.getFaviconModified() == null ? "" : page.getFaviconModified()));
            removeFavicon.setVisible(true);
        } else {
            faviconStatus.setText(text.faviconNone());
            removeFavicon.setVisible(false);
        }
    }

    private void renderPages(DecoyPageGWTDTO page) {
        tableHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.colFile(), text.colUrl(), text.colSize(), text.colModified(), text.colAction());
        int row = 1;
        if (page.getPages() != null) {
            for (final DecoyFileGWTDTO file : page.getPages()) {
                table.setText(row, 0, file.getName() == null ? "" : file.getName());
                table.setText(row, 1, file.getUrl() == null ? "" : file.getUrl());
                table.setText(row, 2, bytes(file.getSize()));
                table.setText(row, 3, file.getModified() == null ? "" : file.getModified());
                table.setWidget(row, 4, removeButton(file));
                row++;
            }
        }
        CellCopy.install(table);
        tableHost.add(table);
    }

    private void renderImages(DecoyPageGWTDTO page) {
        imageHost.clear();
        FlexTable table = new FlexTable();
        table.setStyleName("users-table");
        Tables.header(table, text.colFile(), text.colUrl(), text.colSize(), text.colModified(), text.colAction());
        int row = 1;
        if (page.getImages() != null) {
            for (final DecoyFileGWTDTO file : page.getImages()) {
                table.setText(row, 0, file.getName() == null ? "" : file.getName());
                table.setText(row, 1, file.getUrl() == null ? "" : file.getUrl());
                table.setText(row, 2, bytes(file.getSize()));
                table.setText(row, 3, file.getModified() == null ? "" : file.getModified());
                table.setWidget(row, 4, removeImageButton(file));
                row++;
            }
        }
        CellCopy.install(table);
        imageHost.add(table);
    }

    private FlowPanel removeImageButton(final DecoyFileGWTDTO file) {
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button remove = new Button("−");
        remove.setStyleName("btn-icon danger-fill");
        remove.setTitle(text.removeImage(file.getName()));
        remove.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getDecoy().deleteDecoyImage(file.getName(), reloaded(text.removedImage(file.getName())));
            }
        });
        actions.add(remove);
        return actions;
    }

    private FlowPanel removeButton(final DecoyFileGWTDTO file) {
        FlowPanel actions = new FlowPanel();
        actions.setStyleName("actions");
        Button remove = new Button("−");
        remove.setStyleName("btn-icon danger-fill");
        remove.setTitle(text.removePage(file.getName()));
        remove.addClickHandler(new ClickHandler() {
            @Override
            public void onClick(ClickEvent event) {
                shell.getDecoy().deleteDecoyPage(file.getName(), reloaded(text.removedPage(file.getName())));
            }
        });
        actions.add(remove);
        return actions;
    }

    private void save(boolean enabledValue, String titleValue, final String okMessage) {
        shell.getDecoy().saveDecoy(enabledValue, titleValue == null ? "" : titleValue.trim(), reloaded(okMessage));
    }

    private AsyncCallback<Void> reloaded(final String okMessage) {
        return new AsyncCallback<Void>() {
            @Override
            public void onFailure(Throwable caught) {
                Rpc.showFailure(caught);
                load();
            }

            @Override
            public void onSuccess(Void result) {
                shell.showFlash(okMessage, true);
                load();
            }
        };
    }

    private static String plain(String results) {
        if (results == null) {
            return "";
        }
        return results.replaceAll("<[^>]*>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim();
    }

    private static String fileName(String path) {
        if (path == null) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String bytes(long size) {
        return size + " B";
    }
}
