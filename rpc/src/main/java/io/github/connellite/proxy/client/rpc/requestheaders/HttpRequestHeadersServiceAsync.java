package io.github.connellite.proxy.client.rpc.requestheaders;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;

public interface HttpRequestHeadersServiceAsync {

    void getHttpRequestHeaders(AsyncCallback<HttpRequestHeadersPageGWTDTO> callback);

    void addHttpRequestHeader(String name, String value, AsyncCallback<Void> callback);

    void deleteHttpRequestHeader(long id, AsyncCallback<Void> callback);
}
