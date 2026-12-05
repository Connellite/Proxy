package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One sample of host and process metrics for the dashboard. Load averages below zero are unavailable. */
@Getter
@Setter
@NoArgsConstructor
public class DashboardHostGWTDTO implements IsSerializable {

    private boolean available;
    private double cpuPercent;
    private int logicalProcessors;
    private long memoryUsed;
    private long memoryTotal;
    private long swapUsed;
    private long swapTotal;
    private long diskUsed;
    private long diskTotal;
    private long processUptimeMillis;
    private long osUptimeSeconds;
    private double load1 = -1;
    private double load5 = -1;
    private double load15 = -1;
    private long processRss;
    private int processThreads;
}
