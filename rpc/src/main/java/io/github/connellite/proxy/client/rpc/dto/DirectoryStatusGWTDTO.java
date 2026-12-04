package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DirectoryStatusGWTDTO implements IsSerializable {

    private boolean keytabReadable;
    private String keytabMessage;
    /** DNS-style domain derived from the base DN; the root of the group import tree. */
    private String domain;
    private String lastLdapError;
    private String lastLdapErrorAt;
    private String lastLdapSuccessAt;
}
