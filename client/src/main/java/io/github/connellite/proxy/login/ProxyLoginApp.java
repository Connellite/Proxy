package io.github.connellite.proxy.login;

import com.google.gwt.core.client.EntryPoint;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Element;
import com.google.gwt.i18n.client.LocaleInfo;

public final class ProxyLoginApp implements EntryPoint {
    @Override
    public void onModuleLoad() {
        String language = LocaleInfo.getCurrentLocale().getLocaleName().replace('_', '-');
        Document.get().getDocumentElement().setAttribute("lang", language);
        Element root = Document.get().getElementById("login");
        AbstractLoginForm form = "admin".equalsIgnoreCase(root.getAttribute("data-login"))
                ? new AdminLoginForm() : new WebProxyLoginForm();
        form.render(root);
    }
}
