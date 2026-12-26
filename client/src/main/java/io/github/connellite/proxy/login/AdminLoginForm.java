package io.github.connellite.proxy.login;

import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.FormElement;
import com.google.gwt.dom.client.InputElement;
import com.google.gwt.user.client.Window;

final class AdminLoginForm extends AbstractLoginForm {
    @Override
    String heading() {
        return messages.adminHeading();
    }

    @Override
    String title() {
        return messages.adminTitle();
    }

    @Override
    void addMessages(Element root) {
        Element hint = document.createPElement();
        hint.setClassName("muted");
        hint.setInnerText(messages.adminHint());
        root.appendChild(hint);
        if (Window.Location.getParameter("locked") != null) {
            showMessage(root, messages.adminLocked(), true);
            return;
        }
        if (Window.Location.getParameter("error") != null) {
            showMessage(root, messages.adminError(), true);
            return;
        }
        if (Window.Location.getParameter("logout") != null) {
            showMessage(root, messages.adminLogout(), false);
            return;
        }
    }

    @Override
    void configure(FormElement form, Element root) {
        form.setAction(root.getAttribute("data-action"));
        InputElement csrf = document.createHiddenInputElement();
        csrf.setName(root.getAttribute("data-csrf-name"));
        csrf.setValue(root.getAttribute("data-csrf-token"));
        form.appendChild(csrf);
    }
}
