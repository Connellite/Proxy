package io.github.connellite.proxy.proxy.http;

import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.UserConnectionLog;

class HttpsProxyClientHandler extends HttpProxyClientHandler {

    HttpsProxyClientHandler(ProxyAuthService authService,
                            ProxyMetrics metrics,
                            OutboundConnector outboundConnector,
                            HttpRequestHeaderService requestHeaderService,
                            UserConnectionLog connectionLog) {
        super(authService, metrics, outboundConnector, requestHeaderService, connectionLog);
    }

    @Override
    protected boolean authRequired() {
        return authService.isHttpsAuthRequired();
    }

    @Override
    String getProtocol() {
        return "HTTPS";
    }
}
