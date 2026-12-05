package io.github.connellite.proxy.client.ui.encryption;

import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.EncryptionMessages;
import io.github.connellite.proxy.client.rpc.dto.SelfSignedSubjectGWT;
import io.github.connellite.proxy.client.util.Forms;

/**
 * Self-signed tab of the server certificate and of a site: the server issues the certificate on save.
 * The subject fields are optional; the common name is the server or site name.
 */
public class EncryptionSelfSignedPage extends Composite {

    private final EncryptionMessages text = AppMessages.ENCRYPTION;
    private final TextBox country = new TextBox();
    private final TextBox state = new TextBox();
    private final TextBox locality = new TextBox();
    private final TextBox organization = new TextBox();
    private final TextBox unit = new TextBox();
    private final TextBox email = new TextBox();

    public EncryptionSelfSignedPage(String hint) {
        country.getElement().setAttribute("maxlength", "2");
        country.getElement().setAttribute("placeholder", "US");
        state.getElement().setAttribute("maxlength", "64");
        state.getElement().setAttribute("placeholder", text.selfSignedStatePlaceholder());
        locality.getElement().setAttribute("maxlength", "64");
        locality.getElement().setAttribute("placeholder", text.selfSignedLocalityPlaceholder());
        organization.getElement().setAttribute("maxlength", "64");
        organization.getElement().setAttribute("placeholder", text.selfSignedOrganizationPlaceholder());
        unit.getElement().setAttribute("maxlength", "64");
        unit.getElement().setAttribute("placeholder", text.selfSignedUnitPlaceholder());
        email.getElement().setAttribute("maxlength", "128");
        email.getElement().setAttribute("placeholder", "admin@example.com");

        FlowPanel root = new FlowPanel();
        Label intro = new Label(hint);
        intro.setStyleName("field-hint");
        root.add(intro);
        Label optional = new Label(text.selfSignedSubjectHint());
        optional.setStyleName("field-hint");
        root.add(optional);
        root.add(Forms.twoCol(
                Forms.field(text.selfSignedOrganization(), organization),
                Forms.field(text.selfSignedUnit(), unit)));
        root.add(Forms.twoCol(
                Forms.field(text.selfSignedLocality(), locality),
                Forms.field(text.selfSignedState(), state)));
        root.add(Forms.twoCol(
                Forms.field(text.selfSignedCountry(), country, text.selfSignedCountryHint()),
                Forms.field(text.selfSignedEmail(), email)));
        initWidget(root);
    }

    public void apply(SelfSignedSubjectGWT dto) {
        country.setText(nullToEmpty(dto.getSubjectCountry()));
        state.setText(nullToEmpty(dto.getSubjectState()));
        locality.setText(nullToEmpty(dto.getSubjectLocality()));
        organization.setText(nullToEmpty(dto.getSubjectOrganization()));
        unit.setText(nullToEmpty(dto.getSubjectUnit()));
        email.setText(nullToEmpty(dto.getSubjectEmail()));
    }

    public void write(SelfSignedSubjectGWT dto) {
        dto.setSubjectCountry(country.getText().trim());
        dto.setSubjectState(state.getText().trim());
        dto.setSubjectLocality(locality.getText().trim());
        dto.setSubjectOrganization(organization.getText().trim());
        dto.setSubjectUnit(unit.getText().trim());
        dto.setSubjectEmail(email.getText().trim());
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
