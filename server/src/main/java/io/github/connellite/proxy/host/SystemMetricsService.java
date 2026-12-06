package io.github.connellite.proxy.host;

import io.github.connellite.proxy.util.SuppressExceptions;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.VirtualMemory;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.nio.charset.Charset;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads CPU, memory, swap, the data-directory volume, load and the current process via OSHI. */
@SuppressWarnings("ConstantValue")
@Service
public class SystemMetricsService {

    static {
        // JNA asks Charset.forName for native.encoding before it loads jnidispatch.
        // A native image without that charset only logs a warning and then continues.
        String encoding = System.getProperty("native.encoding");
        if (encoding != null) {
            try {
                Charset.forName(encoding);
            } catch (Exception ex) {
                System.setProperty("native.encoding", "UTF-8");
            }
        }
    }

    private final Path dataDir;
    @Getter(lazy = true)
    private final SystemInfo systemInfo = new SystemInfo();
    /** Previous CPU tick snapshot. The first sample has nothing to compare, so CPU stays at zero. */
    private long[] previousTicks;

    public SystemMetricsService(@Qualifier("dataDir") Path dataDir) {
        this.dataDir = dataDir;
    }

    /**
     * Builds the OSHI processor and WMI/COM off the startup thread. One call per process.
     */
    @Async
    public void warm() {
        snapshot();
    }

    public synchronized HostSnapshot snapshot() {
        HostSnapshot snapshot = new HostSnapshot();
        SystemInfo info = SuppressExceptions.call(this::getSystemInfo);
        if (info == null) {
            return snapshot;
        }
        HardwareAbstractionLayer hardware = SuppressExceptions.call(info::getHardware);
        OperatingSystem operatingSystem = SuppressExceptions.call(info::getOperatingSystem);
        if (hardware != null) {
            CentralProcessor processor = SuppressExceptions.call(hardware::getProcessor);
            if (processor != null) {
                snapshot.setLogicalProcessors(SuppressExceptions.call(processor::getLogicalProcessorCount));
                snapshot.setCpuPercent(cpuPercent(processor));
                fillLoad(snapshot, SuppressExceptions.call(() -> processor.getSystemLoadAverage(3)));
            }
            fillMemory(snapshot, SuppressExceptions.call(hardware::getMemory));
        }
        fillDisk(snapshot);
        if (operatingSystem != null) {
            snapshot.setOsUptimeSeconds(SuppressExceptions.call(operatingSystem::getSystemUptime));
            fillProcess(snapshot, operatingSystem);
        }
        return snapshot;
    }

    private double cpuPercent(CentralProcessor processor) {
        long[] ticks = SuppressExceptions.call(processor::getSystemCpuLoadTicks);
        if (ticks == null) {
            return 0;
        }
        double fraction = 0;
        if (previousTicks != null) {
            long[] earlier = previousTicks;
            fraction = SuppressExceptions.call(() -> processor.getSystemCpuLoadBetweenTicks(earlier), 0d);
        }
        previousTicks = ticks;
        if (fraction < 0) {
            return 0;
        }
        return Math.min(100, fraction * 100.0);
    }

    private static void fillMemory(HostSnapshot snapshot, GlobalMemory memory) {
        if (memory == null) {
            return;
        }
        long total = SuppressExceptions.call(memory::getTotal);
        long available = SuppressExceptions.call(memory::getAvailable);
        snapshot.setMemoryTotal(Math.max(0, total));
        snapshot.setMemoryUsed(Math.max(0, total - available));
        VirtualMemory swap = SuppressExceptions.call(memory::getVirtualMemory);
        if (swap == null) {
            return;
        }
        long swapTotal = SuppressExceptions.call(swap::getSwapTotal);
        long swapUsed = SuppressExceptions.call(swap::getSwapUsed);
        snapshot.setSwapTotal(Math.max(0, swapTotal));
        snapshot.setSwapUsed(Math.max(0, Math.min(swapUsed, swapTotal)));
    }

    /**
     * The volume that holds the data directory.
     */
    private void fillDisk(HostSnapshot snapshot) {
        FileStore store = SuppressExceptions.call(() -> Files.getFileStore(dataDir));
        if (store == null) {
            return;
        }
        long total = SuppressExceptions.call(store::getTotalSpace, 0L);
        long usable = SuppressExceptions.call(store::getUsableSpace, 0L);
        snapshot.setDiskTotal(Math.max(0, total));
        snapshot.setDiskUsed(total > usable ? total - usable : 0);
    }

    private static void fillLoad(HostSnapshot snapshot, double[] load) {
        if (load == null || load.length < 3) {
            return;
        }
        snapshot.setLoad1(load[0]);
        snapshot.setLoad5(load[1]);
        snapshot.setLoad15(load[2]);
    }

    private static void fillProcess(HostSnapshot snapshot, OperatingSystem operatingSystem) {
        OSProcess process = SuppressExceptions.call(operatingSystem::getCurrentProcess);
        if (process == null) {
            return;
        }
        snapshot.setProcessUptimeMillis(Math.max(0, SuppressExceptions.call(process::getUpTime)));
        snapshot.setProcessRss(Math.max(0, SuppressExceptions.call(process::getResidentMemory)));
        snapshot.setProcessThreads(Math.max(0, SuppressExceptions.call(process::getThreadCount)));
    }

}
