package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One header a site sets toward its upstream. */
@Getter
@Setter
@NoArgsConstructor
public class SiteHeaderRowGWTDTO implements IsSerializable {

    private String name;
    /** Text with {@code $remote_addr}, {@code $host} or {@code $scheme}. */
    private String value;

    public SiteHeaderRowGWTDTO(String name, String value) {
        this.name = name;
        this.value = value;
    }
}
