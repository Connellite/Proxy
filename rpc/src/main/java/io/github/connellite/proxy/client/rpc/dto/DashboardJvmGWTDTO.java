package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One sample of JVM memory, threads, garbage collection and loaded classes. */
@Getter
@Setter
@NoArgsConstructor
public class DashboardJvmGWTDTO implements IsSerializable {

    private boolean available;
    private long heapUsed;
    private long heapMax;
    private long heapCommitted;
    private long nonHeapUsed;
    private long nonHeapCommitted;
    private boolean metaspacePresent;
    private long metaspaceUsed;
    private long metaspaceCommitted;
    private boolean directPresent;
    private long directUsed;
    private long directCapacity;
    private long uptimeMillis;
    private int threadCount;
    private int daemonThreadCount;
    private int peakThreadCount;
    private long gcCount;
    private long gcTimeMillis;
    private int loadedClassCount;
    private long unloadedClassCount;
}
