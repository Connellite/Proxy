package io.github.connellite.proxy.login;

import com.google.gwt.core.client.GWT;
import com.google.gwt.dom.client.ButtonElement;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.FormElement;
import com.google.gwt.dom.client.InputElement;
import com.google.gwt.dom.client.LabelElement;
import com.google.gwt.i18n.client.LocaleInfo;
import com.google.gwt.user.client.Cookies;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.ListBox;
import com.google.gwt.user.client.ui.RootPanel;

import java.util.Date;

abstract class AbstractLoginForm {
    private static final long LANGUAGE_COOKIE_LIFETIME = 365L * 24 * 60 * 60 * 1000;

    final LoginMessages messages = GWT.create(LoginMessages.class);
    final Document document = Document.get();

    abstract String heading();

    String title() {
        return heading();
    }

    abstract void addMessages(Element root);

    abstract void configure(FormElement form, Element root);

    final void render(Element root) {
        document.setTitle(title());
        Element heading = document.createHElement(1);
        heading.setInnerText(heading());
        root.appendChild(heading);
        addMessages(root);

        FormElement form = document.createFormElement();
        form.setMethod("post");
        configure(form, root);
        InputElement username = document.createTextInputElement();
        addField(form, username, messages.username(), "username", "username");
        addField(form, document.createPasswordInputElement(), messages.password(), "password", "current-password");

        ButtonElement submit = document.createSubmitButtonElement();
        submit.setClassName("primary");
        submit.setInnerText(messages.signIn());
        form.appendChild(submit);
        root.appendChild(form);
        RootPanel.get().add(languageSelector());
        username.focus();
    }

    private ListBox languageSelector() {
        ListBox languages = new ListBox();
        languages.setStyleName("login-language");
        languages.getElement().setAttribute("aria-label", messages.language());
        languages.setTitle(messages.language());
        String current = LocaleInfo.getCurrentLocale().getLocaleName();
        for (String locale : LocaleInfo.getAvailableLocaleNames()) {
            if ("default".equals(locale)) {
                continue;
            }
            String name = LocaleInfo.getLocaleNativeDisplayName(locale);
            String label = name == null || name.isEmpty()
                    ? locale : name.substring(0, 1).toUpperCase() + name.substring(1);
            languages.addItem(label, locale);
            if (locale.equals(current)) {
                languages.setSelectedIndex(languages.getItemCount() - 1);
            }
        }
        languages.addChangeHandler(event -> {
            Date expires = new Date(System.currentTimeMillis() + LANGUAGE_COOKIE_LIFETIME);
            Cookies.setCookie("proxyLocale", languages.getSelectedValue(), expires, null, "/",
                    "https:".equals(Window.Location.getProtocol()));
            reloadLogin();
        });
        return languages;
    }

    void reloadLogin() {
        Window.Location.reload();
    }

    private void addField(FormElement form, InputElement input, String text, String name, String autocomplete) {
        LabelElement label = document.createLabelElement();
        label.setInnerText(text);
        input.setName(name);
        input.setAttribute("autocomplete", autocomplete);
        input.setAttribute("required", "");
        label.appendChild(input);
        form.appendChild(label);
    }

    final void showMessage(Element root, String text, boolean error) {
        Element message = document.createPElement();
        message.setClassName(error ? "flash err" : "flash ok");
        message.setAttribute("role", error ? "alert" : "status");
        message.setInnerText(text);
        root.appendChild(message);
    }
}
