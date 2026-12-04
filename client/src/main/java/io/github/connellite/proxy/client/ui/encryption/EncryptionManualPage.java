package io.github.connellite.proxy.client.ui.encryption;

import com.google.gwt.user.client.ui.Composite;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextArea;
import com.google.gwt.user.client.ui.TextBox;
import io.github.connellite.proxy.client.messages.AppMessages;
import io.github.connellite.proxy.client.messages.EncryptionMessages;
import io.github.connellite.proxy.client.rpc.dto.PemMaterialGWT;
import io.github.connellite.proxy.client.util.Forms;

/** Certificate chain and private key fields for the Manual tab of the server certificate and of a site. */
public class EncryptionManualPage extends Composite {

    private final EncryptionMessages text = AppMessages.ENCRYPTION;
    private final TextArea certificateChain = new TextArea();
    private final TextBox certificatePath = new TextBox();
    private final TextArea privateKey = new TextArea();
    private final TextBox privateKeyPath = new TextBox();
    private final Label keyHint = new Label();
    private boolean privateKeySaved;

    public EncryptionManualPage() {
        certificatePath.getElement().setAttribute("maxlength", "1024");
        certificatePath.getElement().setAttribute("placeholder", text.certificatePathPlaceholder());
        privateKeyPath.getElement().setAttribute("maxlength", "1024");
        privateKeyPath.getElement().setAttribute("placeholder", text.privateKeyPathPlaceholder());
        certificateChain.setVisibleLines(10);
        certificateChain.getElement().setAttribute("placeholder", text.certificatePlaceholder());
        privateKey.setVisibleLines(8);
        keyHint.setStyleName("field-hint");
        keyHint.setVisible(false);

        FlowPanel root = new FlowPanel();
        root.add(Forms.field(text.certificates(), certificateChain, text.certificatesHint()));
        root.add(Forms.field(text.certificatePath(), certificatePath, text.certificatePathHint()));
        root.add(Forms.field(text.privateKey(), privateKey, text.privateKeyHint()));
        root.add(keyHint);
        root.add(Forms.field(text.privateKeyPath(), privateKeyPath, text.privateKeyPathHint()));
        initWidget(root);
    }

    public void apply(PemMaterialGWT dto) {
        privateKeySaved = dto.isPrivateKeySaved();
        certificateChain.setText(nullToEmpty(dto.getCertificateChain()));
        certificatePath.setText(nullToEmpty(dto.getCertificatePath()));
        privateKey.setText("");
        privateKey.setFocus(false);
        privateKey.getElement().setAttribute("placeholder", privateKeySaved
                ? text.privateKeySavedPlaceholder()
                : text.privateKeyEmptyPlaceholder());
        privateKeyPath.setText(nullToEmpty(dto.getPrivateKeyPath()));
        keyHint.setText(privateKeySaved ? text.privateKeySavedHint() : "");
        keyHint.setVisible(privateKeySaved);
    }

    public void write(PemMaterialGWT dto) {
        dto.setCertificateChain(certificateChain.getText());
        dto.setCertificatePath(certificatePath.getText().trim());
        dto.setPrivateKey(privateKey.getText());
        dto.setPrivateKeyPath(privateKeyPath.getText().trim());
        dto.setPrivateKeySaved(privateKeySaved);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
