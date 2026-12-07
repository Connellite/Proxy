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
public class DecoyPageGWTDTO implements IsSerializable {

    private boolean enabled;
    private String title = "";
    private List<DecoyFileGWTDTO> pages = new ArrayList<>();
    private List<DecoyFileGWTDTO> images = new ArrayList<>();
    private boolean faviconPresent;
    private String faviconName = "";
    private long faviconSize;
    private String faviconModified = "";
}
