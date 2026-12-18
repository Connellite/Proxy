package io.github.connellite.proxy.host;

import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.util.SuppressExceptions;
import io.github.connellite.proxy.util.jna.LinuxStatvfs;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.CentralProcessor.TickType;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.NetworkIF;
import oshi.hardware.VirtualMemory;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.nio.charset.Charset;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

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
    private final SettingsService settingsService;
    @Getter(lazy = true)
    private final SystemInfo systemInfo = new SystemInfo();
    /** Previous CPU tick snapshot. The first sample has nothing to compare, so CPU stays at zero. */
    private long[] previousTicks;
    private String previousNic = "";
    private long previousNicBytes;
    private long previousNicNanos;

    public SystemMetricsService(@Qualifier("dataDir") Path dataDir, SettingsService settingsService) {
        this.dataDir = dataDir;
        this.settingsService = settingsService;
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
                fillCpu(snapshot, processor);
                fillLoad(snapshot, SuppressExceptions.call(() -> processor.getSystemLoadAverage(3)));
            }
            fillMemory(snapshot, SuppressExceptions.call(hardware::getMemory));
            fillNetwork(snapshot, hardware);
        }
        fillDisk(snapshot);
        fillInodes(snapshot);
        if (operatingSystem != null) {
            snapshot.setOsUptimeSeconds(SuppressExceptions.call(operatingSystem::getSystemUptime));
            fillProcess(snapshot, operatingSystem);
        }
        return snapshot;
    }

    /**
     * Busy percent and the five ring slices from one tick pair. Busy is everything except idle and iowait.
     * The first sample has nothing to compare, so every value stays zero.
     */
    private void fillCpu(HostSnapshot snapshot, CentralProcessor processor) {
        long[] ticks = SuppressExceptions.call(processor::getSystemCpuLoadTicks);
        if (ticks == null) {
            return;
        }
        long[] earlier = previousTicks;
        previousTicks = ticks;
        if (earlier == null) {
            return;
        }
        int length = Math.min(ticks.length, earlier.length);
        long[] delta = new long[length];
        long total = 0;
        for (int i = 0; i < length; i++) {
            long change = ticks[i] - earlier[i];
            if (change < 0) {
                change = 0;
            }
            delta[i] = change;
            total += change;
        }
        if (total <= 0) {
            return;
        }
        double user = tickShare(delta, total, TickType.USER) + tickShare(delta, total, TickType.NICE);
        double system = tickShare(delta, total, TickType.SYSTEM) + tickShare(delta, total, TickType.IRQ)
                + tickShare(delta, total, TickType.SOFTIRQ);
        double iowait = tickShare(delta, total, TickType.IOWAIT);
        double steal = tickShare(delta, total, TickType.STEAL);
        double idle = tickShare(delta, total, TickType.IDLE);
        snapshot.setCpuUserPercent(user);
        snapshot.setCpuSystemPercent(system);
        snapshot.setCpuIowaitPercent(iowait);
        snapshot.setCpuStealPercent(steal);
        snapshot.setCpuIdlePercent(idle);
        double busy = 100.0 - idle - iowait;
        if (busy < 0) {
            busy = 0;
        }
        snapshot.setCpuPercent(Math.min(100, busy));
    }

    private static double tickShare(long[] delta, long total, TickType type) {
        int index = type.getIndex();
        if (index >= delta.length) {
            return 0;
        }
        return delta[index] * 100.0 / total;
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

    /**
     * Free inodes, as a percent, on the volume that holds the data directory.
     */
    private void fillInodes(HostSnapshot snapshot) {
        snapshot.setInodesFreePercent(LinuxStatvfs.freePercent(dataDir));
    }

    private void fillNetwork(HostSnapshot snapshot, HardwareAbstractionLayer hardware) {
        List<NetworkIF> nics = SuppressExceptions.call(() -> hardware.getNetworkIFs(false));
        if (nics == null || nics.isEmpty()) {
            return;
        }
        List<String> names = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (NetworkIF nic : nics) {
            String name = nic.getName() == null ? "" : nic.getName();
            names.add(name);
            labels.add(adapterLabel(nic));
        }
        snapshot.setNetworkNames(names);
        snapshot.setNetworkLabels(labels);
        NetworkIF chosen = findNamed(nics, settingsService.networkInterfaceName());
        if (chosen == null) {
            chosen = firstAddressed(nics);
        }
        if (chosen == null) {
            chosen = nics.get(0);
        }
        String name = chosen.getName() == null ? "" : chosen.getName();
        snapshot.setSelectedNetworkInterface(name);
        SuppressExceptions.call(chosen::updateAttributes);
        long bytes = SuppressExceptions.call(chosen::getBytesRecv) + SuppressExceptions.call(chosen::getBytesSent);
        long now = System.nanoTime();
        if (Objects.equals(name, previousNic) && previousNicNanos > 0 && now > previousNicNanos) {
            double seconds = (now - previousNicNanos) / 1_000_000_000.0;
            long delta = Math.max(0, bytes - previousNicBytes);
            long perSecond = seconds > 0 ? (long) (delta / seconds) : 0;
            snapshot.setNetworkBytesPerSecond(perSecond);
            long speed = SuppressExceptions.call(chosen::getSpeed);
            if (speed > 0 && seconds > 0) {
                double percent = (delta * 8.0) / seconds / speed * 100.0;
                snapshot.setNetworkPercent(Math.max(0, Math.min(100, percent)));
            }
        }
        previousNic = name;
        previousNicBytes = bytes;
        previousNicNanos = now;
    }

    private static NetworkIF findNamed(List<NetworkIF> nics, String saved) {
        if (saved == null || saved.isEmpty()) {
            return null;
        }
        for (NetworkIF nic : nics) {
            if (saved.equals(nic.getName())) {
                return nic;
            }
        }
        return null;
    }

    private static NetworkIF firstAddressed(List<NetworkIF> nics) {
        for (NetworkIF nic : nics) {
            if (nic.getIfOperStatus() != NetworkIF.IfOperStatus.UP) {
                continue;
            }
            String[] addresses = nic.getIPv4addr();
            if (addresses != null && addresses.length > 0 && addresses[0] != null && !addresses[0].isEmpty()) {
                return nic;
            }
        }
        return null;
    }

    private static String adapterLabel(NetworkIF nic) {
        String display = nic.getDisplayName();
        String name = nic.getName() == null ? "" : nic.getName();
        if (display == null || display.isEmpty() || display.equals(name)) {
            return name;
        }
        return display + " (" + name + ")";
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
