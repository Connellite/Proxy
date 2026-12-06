package io.github.connellite.proxy.host;

import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.util.SuppressExceptions;
import org.springframework.stereotype.Service;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ClassLoadingMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.util.List;

/** Reads JVM heap, metaspace, direct buffers, threads and garbage collection. */
@Service
public class JvmMetricsService {

    public DashboardJvmGWTDTO snapshot() {
        DashboardJvmGWTDTO dto = new DashboardJvmGWTDTO();
        MemoryMXBean memoryBean = SuppressExceptions.call(ManagementFactory::getMemoryMXBean);
        if (memoryBean != null) {
            MemoryUsage heap = SuppressExceptions.call(memoryBean::getHeapMemoryUsage);
            if (heap != null) {
                dto.setHeapUsed(used(heap));
                dto.setHeapMax(SuppressExceptions.call(heap::getMax));
                dto.setHeapCommitted(committed(heap));
            }
            MemoryUsage nonHeap = SuppressExceptions.call(memoryBean::getNonHeapMemoryUsage);
            if (nonHeap != null) {
                dto.setNonHeapUsed(used(nonHeap));
                dto.setNonHeapCommitted(committed(nonHeap));
            }
        }
        fillMetaspace(dto);
        fillDirect(dto);
        RuntimeMXBean runtime = SuppressExceptions.call(ManagementFactory::getRuntimeMXBean);
        if (runtime != null) {
            dto.setUptimeMillis(Math.max(0, SuppressExceptions.call(runtime::getUptime)));
        }
        ThreadMXBean threads = SuppressExceptions.call(ManagementFactory::getThreadMXBean);
        if (threads != null) {
            dto.setThreadCount(Math.max(0, SuppressExceptions.call(threads::getThreadCount)));
            dto.setDaemonThreadCount(Math.max(0, SuppressExceptions.call(threads::getDaemonThreadCount)));
            dto.setPeakThreadCount(Math.max(0, SuppressExceptions.call(threads::getPeakThreadCount)));
        }
        fillGc(dto);
        ClassLoadingMXBean classes = SuppressExceptions.call(ManagementFactory::getClassLoadingMXBean);
        if (classes != null) {
            dto.setLoadedClassCount(Math.max(0, SuppressExceptions.call(classes::getLoadedClassCount)));
            dto.setUnloadedClassCount(Math.max(0, SuppressExceptions.call(classes::getUnloadedClassCount)));
        }
        return dto;
    }

    private static long used(MemoryUsage usage) {
        return SuppressExceptions.call(() -> Math.max(0, usage.getUsed()), 0L);
    }

    private static long committed(MemoryUsage usage) {
        return SuppressExceptions.call(() -> Math.max(0, usage.getCommitted()), 0L);
    }

    private static void fillMetaspace(DashboardJvmGWTDTO dto) {
        List<MemoryPoolMXBean> pools = SuppressExceptions.call(ManagementFactory::getMemoryPoolMXBeans);
        if (pools == null) {
            return;
        }
        for (MemoryPoolMXBean pool : pools) {
            MemoryType type = SuppressExceptions.call(pool::getType);
            String name = SuppressExceptions.call(pool::getName);
            if (type != MemoryType.NON_HEAP || !"Metaspace".equals(name)) {
                continue;
            }
            MemoryUsage usage = SuppressExceptions.call(pool::getUsage);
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
        List<BufferPoolMXBean> pools = SuppressExceptions.call(
                () -> ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class));
        if (pools == null) {
            return;
        }
        for (BufferPoolMXBean pool : pools) {
            String name = SuppressExceptions.call(pool::getName);
            if (!"direct".equals(name)) {
                continue;
            }
            dto.setDirectPresent(true);
            dto.setDirectUsed(Math.max(0, SuppressExceptions.call(pool::getMemoryUsed)));
            dto.setDirectCapacity(Math.max(0, SuppressExceptions.call(pool::getTotalCapacity)));
            return;
        }
    }

    private static void fillGc(DashboardJvmGWTDTO dto) {
        List<GarbageCollectorMXBean> collectors = SuppressExceptions.call(ManagementFactory::getGarbageCollectorMXBeans);
        if (collectors == null) {
            return;
        }
        long count = 0;
        long time = 0;
        for (GarbageCollectorMXBean collector : collectors) {
            long collections = SuppressExceptions.call(collector::getCollectionCount);
            long millis = SuppressExceptions.call(collector::getCollectionTime);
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
