package io.github.connellite.proxy.login;

import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.FormElement;
import com.google.gwt.user.client.Window;

final class WebProxyLoginForm extends AbstractLoginForm {
    @Override
    String heading() {
        return messages.webProxyHeading();
    }

    @Override
    void addMessages(Element root) {
        String status = root.getAttribute("data-status");
        if ("401".equals(status)) {
            showMessage(root, messages.webProxyDenied(), true);
            return;
        }
        if ("429".equals(status)) {
            showMessage(root, messages.webProxyLimited(), true);
            return;
        }
    }

    @Override
    void configure(FormElement form, Element root) {
        form.setAction("/login");
    }

    @Override
    void reloadLogin() {
        // A failed login renders this page directly in response to POST /login.
        Window.Location.replace("/");
    }
}
