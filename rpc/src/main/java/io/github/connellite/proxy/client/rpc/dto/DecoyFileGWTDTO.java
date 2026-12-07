package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DecoyFileGWTDTO implements IsSerializable {

    private String name;
    /** Path a visitor opens, {@code /} for {@code index.md}. */
    private String url;
    private long size;
    /** Local time the file was last written, {@code yyyy-MM-dd HH:mm}. */
    private String modified;
}
