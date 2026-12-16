package io.github.connellite.proxy.host;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * One sample of host and process metrics. Load averages below zero mean the operating system
 * did not report them.
 */
@Getter
public final class HostSnapshot {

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

    void setCpuPercent(double cpuPercent) {
        this.cpuPercent = cpuPercent;
    }

    void setCpuUserPercent(double cpuUserPercent) {
        this.cpuUserPercent = cpuUserPercent;
    }

    void setCpuSystemPercent(double cpuSystemPercent) {
        this.cpuSystemPercent = cpuSystemPercent;
    }

    void setCpuIowaitPercent(double cpuIowaitPercent) {
        this.cpuIowaitPercent = cpuIowaitPercent;
    }

    void setCpuStealPercent(double cpuStealPercent) {
        this.cpuStealPercent = cpuStealPercent;
    }

    void setCpuIdlePercent(double cpuIdlePercent) {
        this.cpuIdlePercent = cpuIdlePercent;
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

    void setInodesFreePercent(double inodesFreePercent) {
        this.inodesFreePercent = inodesFreePercent;
    }

    void setNetworkPercent(double networkPercent) {
        this.networkPercent = networkPercent;
    }

    void setNetworkBytesPerSecond(long networkBytesPerSecond) {
        this.networkBytesPerSecond = networkBytesPerSecond;
    }

    void setSelectedNetworkInterface(String selectedNetworkInterface) {
        this.selectedNetworkInterface = selectedNetworkInterface;
    }

    void setNetworkNames(List<String> networkNames) {
        this.networkNames = networkNames;
    }

    void setNetworkLabels(List<String> networkLabels) {
        this.networkLabels = networkLabels;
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
