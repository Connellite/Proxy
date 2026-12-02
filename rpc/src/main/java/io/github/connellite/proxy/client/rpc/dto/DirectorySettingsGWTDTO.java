package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class DirectorySettingsGWTDTO implements IsSerializable {

    private SshAuthModeGWT sshAuthMode = SshAuthModeGWT.LOCAL;

    private String krbRealm;
    private String krbServicePrincipal;
    private String krbKeytabPath;

    private String ldapUrl;
    private String ldapBaseDn;
    private boolean ldapAnonymous;
    private String ldapBindDn;
    /** Write-only. Blank on save keeps the stored password; never sent back to the browser. */
    private String ldapBindPassword;
    private boolean ldapBindPasswordSet;
    private boolean ldapStartTls;

    private String ldapGroupFilter;
    private String ldapUserGroupsFilter;
    private String ldapGroupByNameFilter;
    private String ldapUserFilter;
    private String ldapExternalIdAttribute;
    private boolean ldapExternalIdBinary;
    private String ldapUsernameAttribute;
    private boolean ldapStripRealm;

    private DirectoryStatusGWTDTO status;
    private List<ProxyGroupRowGWTDTO> groups = new ArrayList<>();
}
