package io.github.connellite.proxy.gwt.requestheaders;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;
import io.github.connellite.proxy.client.rpc.requestheaders.HttpRequestHeadersService;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.model.HttpRequestHeader;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
@RequiredArgsConstructor
public class HttpRequestHeadersServiceImpl extends GwtRemoteServiceServlet implements HttpRequestHeadersService {

    private final HttpRequestHeaderService requestHeaderService;
    private final AdminRpcSupport rpc;

    @Override
    public HttpRequestHeadersPageGWTDTO getHttpRequestHeaders() {
        HttpRequestHeadersPageGWTDTO page = new HttpRequestHeadersPageGWTDTO();
        page.setHeaders(new ArrayList<>());
        for (HttpRequestHeader header : requestHeaderService.findAll()) {
            HttpRequestHeaderRowGWTDTO row = new HttpRequestHeaderRowGWTDTO();
            row.setId(header.getId());
            row.setName(header.getName());
            row.setValue(header.getValue() == null ? "" : header.getValue());
            page.getHeaders().add(row);
        }
        return page;
    }

    @Override
    public void addHttpRequestHeader(String name, String value) throws AdminRpcException {
        try {
            requestHeaderService.add(name, value);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to add strip header", ex);
        }
    }

    @Override
    public void deleteHttpRequestHeader(long id) throws AdminRpcException {
        try {
            requestHeaderService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete strip header", ex);
        }
    }
}
