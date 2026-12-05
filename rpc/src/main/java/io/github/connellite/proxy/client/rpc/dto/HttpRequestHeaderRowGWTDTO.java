package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class HttpRequestHeaderRowGWTDTO implements IsSerializable {

    private long id;
    private String name;
    /** Empty removes the header. A value adds it or replaces the one the client sent. */
    private String value;
}
