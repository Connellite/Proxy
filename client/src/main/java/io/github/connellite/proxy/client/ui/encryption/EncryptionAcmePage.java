package io.github.connellite.proxy.client.ui.encryption;

import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.shared.HandlerRegistration;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.CheckBox;
import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.EncryptionMessages;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.util.BindHostList;
import io.github.connellite.proxy.client.util.Forms;
import io.github.connellite.proxy.client.util.PlainIntegerBox;

/** Directory, contact, and renewal fields for the encryption ACME tab. */
public class EncryptionAcmePage extends Composite {

    private final EncryptionMessages text = AppMessages.ENCRYPTION;
    private final TextBox directoryUrl = new TextBox();
    private final TextBox contactEmail = new TextBox();
    private final CheckBox terms = Forms.checkbox(text.acmeTerms());
    private final BindHostList httpBindHost = new BindHostList();
    private final PlainIntegerBox renewWithinDays = new PlainIntegerBox();
    private final Label ordering = new Label(text.acmeOrdering());
    private final Button resetAccount = new Button(text.acmeResetAccount());

    public EncryptionAcmePage() {
        directoryUrl.getElement().setAttribute("maxlength", "1024");
        directoryUrl.getElement().setAttribute("placeholder", text.acmeDirectoryUrlPlaceholder());
        contactEmail.getElement().setAttribute("maxlength", "254");
        renewWithinDays.setMin(1);
        renewWithinDays.setMax(60);
        ordering.setStyleName("field-hint");
        ordering.setVisible(false);
        resetAccount.setStyleName("button");

        FlowPanel root = new FlowPanel();
        root.add(Forms.field(text.acmeDirectoryUrl(), directoryUrl, text.acmeDirectoryUrlHint()));
        root.add(Forms.field(text.acmeContactEmail(), contactEmail, text.acmeContactEmailHint()));
        root.add(terms);
        root.add(Forms.field(text.acmeHttpBind(), httpBindHost, text.acmeHttpBindHint()));
        root.add(Forms.field(text.acmeRenewWithinDays(), renewWithinDays, text.acmeRenewWithinDaysHint()));
        root.add(ordering);
        root.add(Forms.field(text.acmeAccount(), resetAccount, text.acmeResetAccountHint()));
        initWidget(root);
    }

    public HandlerRegistration addResetAccountHandler(ClickHandler handler) {
        return resetAccount.addClickHandler(handler);
    }

    public void apply(EncryptionGWTDTO dto) {
        directoryUrl.setText(nullToEmpty(dto.getAcmeDirectoryUrl()));
        contactEmail.setText(nullToEmpty(dto.getAcmeContactEmail()));
        terms.setValue(dto.isAcmeTermsAccepted());
        httpBindHost.fill(dto.getBindHostOptions(), dto.getAcmeHttpBindHost());
        renewWithinDays.setIntValue(dto.getAcmeRenewWithinDays() > 0 ? dto.getAcmeRenewWithinDays() : 30);
        setOrdering(dto.isAcmeOrdering());
    }

    public void setOrdering(boolean active) {
        ordering.setVisible(active);
        resetAccount.setEnabled(!active);
    }

    public void write(EncryptionGWTDTO dto) {
        dto.setAcmeDirectoryUrl(directoryUrl.getText().trim());
        dto.setAcmeContactEmail(contactEmail.getText().trim());
        dto.setAcmeTermsAccepted(terms.getValue());
        dto.setAcmeHttpBindHost(httpBindHost.selected());
        Integer renewDays = renewWithinDays.getIntValue();
        dto.setAcmeRenewWithinDays(renewDays == null ? 0 : renewDays);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
