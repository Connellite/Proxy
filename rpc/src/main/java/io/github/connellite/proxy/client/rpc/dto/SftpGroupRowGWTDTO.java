package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SftpGroupRowGWTDTO implements IsSerializable {

    private long groupId;
    private String name;
    private boolean sshAccess;
    private String root;
    private boolean readOnly;
    private int priority;
}
