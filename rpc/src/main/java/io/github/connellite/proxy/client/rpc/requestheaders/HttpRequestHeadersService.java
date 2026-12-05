package io.github.connellite.proxy.client.rpc.requestheaders;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;

@RemoteServiceRelativePath("rpc/requestheaders")
public interface HttpRequestHeadersService extends RemoteService {

    HttpRequestHeadersPageGWTDTO getHttpRequestHeaders();

    void addHttpRequestHeader(String name, String value) throws AdminRpcException;

    void deleteHttpRequestHeader(long id) throws AdminRpcException;
}
