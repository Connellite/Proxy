package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** One sample of host and process metrics for the dashboard. Load averages below zero are unavailable. */
@Getter
@Setter
@NoArgsConstructor
public class DashboardHostGWTDTO implements IsSerializable {

    private double cpuPercent;
    private double cpuUserPercent;
    private double cpuSystemPercent;
    private double cpuIowaitPercent;
    private double cpuStealPercent;
    private double cpuIdlePercent;
    private int logicalProcessors;
    private long memoryUsed;
    private long memoryTotal;
    private long swapUsed;
    private long swapTotal;
    private long diskUsed;
    private long diskTotal;
    // Free inodes as a percent of the volume total. Below zero means unavailable.
    private double inodesFreePercent = -1;
    private double networkPercent;
    private long networkBytesPerSecond;
    private String selectedNetworkInterface = "";
    private List<String> networkNames = new ArrayList<>();
    private List<String> networkLabels = new ArrayList<>();
    private long processUptimeMillis;
    private long osUptimeSeconds;
    private double load1 = -1;
    private double load5 = -1;
    private double load15 = -1;
    private long processRss;
    private int processThreads;
}
