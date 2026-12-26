package io.github.connellite.proxy.login;

import com.google.gwt.core.client.GWT;
import com.google.gwt.dom.client.ButtonElement;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.FormElement;
import com.google.gwt.dom.client.InputElement;
import com.google.gwt.dom.client.LabelElement;

abstract class AbstractLoginForm {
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
        username.focus();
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
