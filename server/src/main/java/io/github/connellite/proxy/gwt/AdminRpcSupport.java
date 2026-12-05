package io.github.connellite.proxy.gwt;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.dto.AppSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminRpcSupport {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter QUERY_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ZoneId appZoneId;

    public AdminRpcException toRpcException(String action, Throwable ex) {
        log.error(action, ex);
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (StringUtils.isBlank(message)) {
            message = root.getClass().getSimpleName();
        }
        return new AdminRpcException(message);
    }

    public String formatInstant(Instant instant) {
        if (instant == null) {
            return null;
        }
        return DATE_TIME_FMT.format(instant.atZone(appZoneId));
    }

    public String formatDate(Instant instant) {
        return DATE_FMT.format(instant.atZone(appZoneId).toLocalDate());
    }

    public String formatQueryTime(Instant instant) {
        return QUERY_TIME_FMT.format(instant.atZone(appZoneId));
    }

    public ZoneId zoneId() {
        return appZoneId;
    }

    public static String bindLabel(boolean running, String host, int port) {
        return running ? host + ":" + port : "stopped";
    }

    public static String dnsPublicHost(AppSettings settings) {
        String serverName = settings.getHttpsServerName();
        if (serverName != null && !serverName.isBlank()) {
            return serverName.trim();
        }
        String advertised = settings.getRelayAdvertisedAddress();
        if (advertised != null && !advertised.isBlank()) {
            return advertised.trim();
        }
        return "";
    }

    public static RelayAllowRowGWTDTO allowRow(Long id, String cidr) {
        RelayAllowRowGWTDTO row = new RelayAllowRowGWTDTO();
        row.setId(id);
        row.setCidr(cidr);
        return row;
    }
}
