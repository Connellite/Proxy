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
public class SftpPageGWTDTO implements IsSerializable {

    private boolean sshEnabled;
    private boolean sshRunning;
    private int sshPort;
    private List<SftpGroupRowGWTDTO> groups = new ArrayList<>();
    private List<SftpUserRowGWTDTO> users = new ArrayList<>();
}
