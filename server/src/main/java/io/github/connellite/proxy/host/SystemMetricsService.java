package io.github.connellite.proxy.host;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.VirtualMemory;
import oshi.software.os.OSFileStore;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.nio.charset.Charset;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Reads CPU, memory, swap, the data-directory volume, load and the current process via OSHI. */
@Slf4j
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
    private SystemInfo systemInfo;
    /** Previous CPU tick snapshot. The first sample has nothing to compare, so CPU stays at zero. */
    private long[] previousTicks;
    private boolean failureLogged;

    public SystemMetricsService(@Qualifier("dataDir") Path dataDir) {
        this.dataDir = dataDir;
    }

    public synchronized HostSnapshot snapshot() {
        try {
            SystemInfo info = systemInfo();
            HardwareAbstractionLayer hardware = info.getHardware();
            OperatingSystem operatingSystem = info.getOperatingSystem();
            CentralProcessor processor = hardware.getProcessor();
            HostSnapshot snapshot = new HostSnapshot();
            snapshot.setAvailable(true);
            snapshot.setLogicalProcessors(processor.getLogicalProcessorCount());
            snapshot.setCpuPercent(cpuPercent(processor));
            fillMemory(snapshot, hardware.getMemory());
            fillDisk(snapshot, operatingSystem);
            snapshot.setOsUptimeSeconds(operatingSystem.getSystemUptime());
            fillLoad(snapshot, processor.getSystemLoadAverage(3));
            fillProcess(snapshot, operatingSystem);
            return snapshot;
        } catch (Throwable ex) {
            if (!failureLogged) {
                log.warn("Host metrics unavailable: {}", ex.toString());
                failureLogged = true;
            }
            return HostSnapshot.unavailable();
        }
    }

    private SystemInfo systemInfo() {
        if (systemInfo == null) {
            systemInfo = new SystemInfo();
        }
        return systemInfo;
    }

    private double cpuPercent(CentralProcessor processor) {
        long[] ticks = processor.getSystemCpuLoadTicks();
        double fraction = 0;
        if (previousTicks != null) {
            fraction = processor.getSystemCpuLoadBetweenTicks(previousTicks);
        }
        previousTicks = ticks;
        if (fraction < 0) {
            return 0;
        }
        return Math.min(100, fraction * 100.0);
    }

    private static void fillMemory(HostSnapshot snapshot, GlobalMemory memory) {
        long total = memory.getTotal();
        long used = total - memory.getAvailable();
        snapshot.setMemoryTotal(Math.max(0, total));
        snapshot.setMemoryUsed(Math.max(0, used));
        VirtualMemory swap = memory.getVirtualMemory();
        long swapTotal = swap.getSwapTotal();
        long swapUsed = swap.getSwapUsed();
        snapshot.setSwapTotal(Math.max(0, swapTotal));
        snapshot.setSwapUsed(Math.max(0, Math.min(swapUsed, swapTotal)));
    }

    private void fillDisk(HostSnapshot snapshot, OperatingSystem operatingSystem) {
        OSFileStore store = storeFor(dataDir, operatingSystem.getFileSystem().getFileStores());
        if (store == null) {
            return;
        }
        long total = store.getTotalSpace();
        long usable = store.getUsableSpace();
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
        OSProcess process = operatingSystem.getCurrentProcess();
        snapshot.setProcessUptimeMillis(Math.max(0, process.getUpTime()));
        snapshot.setProcessRss(Math.max(0, process.getResidentMemory()));
        snapshot.setProcessThreads(Math.max(0, process.getThreadCount()));
    }

    /** The file store whose mount is the longest prefix of the data directory. */
    private static OSFileStore storeFor(Path dataDir, List<OSFileStore> stores) {
        Path dir = dataDir.toAbsolutePath().normalize();
        OSFileStore best = null;
        int bestLength = -1;
        for (OSFileStore store : stores) {
            String mount = store.getMount();
            if (!covers(dir, mount)) {
                continue;
            }
            int length = mount.length();
            if (length > bestLength) {
                best = store;
                bestLength = length;
            }
        }
        return best;
    }

    private static boolean covers(Path dir, String mount) {
        if (mount == null || mount.isBlank()) {
            return false;
        }
        try {
            Path mountPath = Path.of(mount.trim()).toAbsolutePath().normalize();
            if (dir.startsWith(mountPath)) {
                return true;
            }
            String dirText = dir.toString().toLowerCase(Locale.ROOT);
            String mountText = mountPath.toString().toLowerCase(Locale.ROOT);
            return dirText.startsWith(mountText);
        } catch (InvalidPathException ex) {
            return false;
        }
    }
}
