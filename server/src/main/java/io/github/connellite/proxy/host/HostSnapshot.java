package io.github.connellite.proxy.host;

import lombok.Getter;

/**
 * One sample of host and process metrics. Load averages below zero mean the operating system
 * did not report them.
 */
@Getter
public final class HostSnapshot {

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

    static HostSnapshot unavailable() {
        return new HostSnapshot();
    }

    void setAvailable(boolean available) {
        this.available = available;
    }

    void setCpuPercent(double cpuPercent) {
        this.cpuPercent = cpuPercent;
    }

    void setLogicalProcessors(int logicalProcessors) {
        this.logicalProcessors = logicalProcessors;
    }

    void setMemoryUsed(long memoryUsed) {
        this.memoryUsed = memoryUsed;
    }

    void setMemoryTotal(long memoryTotal) {
        this.memoryTotal = memoryTotal;
    }

    void setSwapUsed(long swapUsed) {
        this.swapUsed = swapUsed;
    }

    void setSwapTotal(long swapTotal) {
        this.swapTotal = swapTotal;
    }

    void setDiskUsed(long diskUsed) {
        this.diskUsed = diskUsed;
    }

    void setDiskTotal(long diskTotal) {
        this.diskTotal = diskTotal;
    }

    void setProcessUptimeMillis(long processUptimeMillis) {
        this.processUptimeMillis = processUptimeMillis;
    }

    void setOsUptimeSeconds(long osUptimeSeconds) {
        this.osUptimeSeconds = osUptimeSeconds;
    }

    void setLoad1(double load1) {
        this.load1 = load1;
    }

    void setLoad5(double load5) {
        this.load5 = load5;
    }

    void setLoad15(double load15) {
        this.load15 = load15;
    }

    void setProcessRss(long processRss) {
        this.processRss = processRss;
    }

    void setProcessThreads(int processThreads) {
        this.processThreads = processThreads;
    }
}
