package io.github.connellite.proxy.host;

import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.util.SuppressExceptions;
import org.springframework.stereotype.Service;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;

/** Reads JVM heap, metaspace, direct buffers, threads and garbage collection. */
@Service
public class JvmMetricsService {

    public DashboardJvmGWTDTO snapshot() {
        DashboardJvmGWTDTO dto = new DashboardJvmGWTDTO();
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        dto.setHeapUsed(used(heap));
        dto.setHeapMax(SuppressExceptions.call(heap::getMax, 0L));
        dto.setHeapCommitted(committed(heap));
        MemoryUsage nonHeap = ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage();
        dto.setNonHeapUsed(used(nonHeap));
        dto.setNonHeapCommitted(committed(nonHeap));
        fillMetaspace(dto);
        fillDirect(dto);
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        dto.setUptimeMillis(Math.max(0, runtime.getUptime()));
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        dto.setThreadCount(Math.max(0, threads.getThreadCount()));
        dto.setDaemonThreadCount(Math.max(0, threads.getDaemonThreadCount()));
        dto.setPeakThreadCount(Math.max(0, threads.getPeakThreadCount()));
        fillGc(dto);
        ClassLoadingMXBean classes = ManagementFactory.getClassLoadingMXBean();
        dto.setLoadedClassCount(Math.max(0, classes.getLoadedClassCount()));
        dto.setUnloadedClassCount(Math.max(0, classes.getUnloadedClassCount()));
        return dto;
    }

    private static long used(MemoryUsage usage) {
        return SuppressExceptions.call(() -> Math.max(0, usage.getUsed()), 0L);
    }

    private static long committed(MemoryUsage usage) {
        return SuppressExceptions.call(() -> Math.max(0, usage.getCommitted()), 0L);
    }

    private static void fillMetaspace(DashboardJvmGWTDTO dto) {
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.NON_HEAP || !"Metaspace".equals(pool.getName())) {
                continue;
            }
            MemoryUsage usage = pool.getUsage();
            if (usage == null) {
                return;
            }
            dto.setMetaspacePresent(true);
            dto.setMetaspaceUsed(used(usage));
            dto.setMetaspaceCommitted(committed(usage));
            return;
        }
    }

    private static void fillDirect(DashboardJvmGWTDTO dto) {
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            if (!"direct".equals(pool.getName())) {
                continue;
            }
            dto.setDirectPresent(true);
            dto.setDirectUsed(Math.max(0, pool.getMemoryUsed()));
            dto.setDirectCapacity(Math.max(0, pool.getTotalCapacity()));
            return;
        }
    }

    private static void fillGc(DashboardJvmGWTDTO dto) {
        long count = 0;
        long time = 0;
        for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            long collections = collector.getCollectionCount();
            long millis = collector.getCollectionTime();
            if (collections > 0) {
                count += collections;
            }
            if (millis > 0) {
                time += millis;
            }
        }
        dto.setGcCount(count);
        dto.setGcTimeMillis(time);
    }
}
