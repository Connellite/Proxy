package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Imported group, or an AD group offered for import ({@code id == 0}).
 */
@Getter
@Setter
@NoArgsConstructor
public class ProxyGroupRowGWTDTO implements IsSerializable {

    private long id;
    private String name;
    /** Group objectSid. */
    private String externalName;
    private boolean sshAccess;
    private boolean uiAccess;
    /** For AD listings: a local group with this SID already exists. */
    private boolean imported;
}
