package io.github.connellite.proxy.config.substitution;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

// Netty probes Arena.ofShared() on the build JVM, but Native Image with Truffle runtime
// compilation cannot use shared arenas. Let Netty select its fallback cleaner instead.
// https://github.com/netty/netty/issues/17172
@TargetClass(className = "io.netty.util.internal.CleanerJava25")
final class NettyCleanerJava25Substitution {
    @Substitute
    static boolean isSupported() {
        return false;
    }
}
