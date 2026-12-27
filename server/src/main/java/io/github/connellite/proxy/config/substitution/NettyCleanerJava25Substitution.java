package io.github.connellite.proxy.config.substitution;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

// Netty probes Arena.ofShared() on the build JVM, but Native Image with Truffle runtime
// compilation cannot use shared arenas. Let Netty select its fallback cleaner instead.
//
// TODO: Remove after upgrading Netty to 4.2.23.Final or later.
// CleanerJava25 probes shared arena support at build time,
// producing a false positive in Native Image with Truffle
// runtime compilation.
//
// Issue: https://github.com/netty/netty/issues/17172
// Fix:   https://github.com/netty/netty/pull/18688
@Deprecated(forRemoval = true)
@TargetClass(className = "io.netty.util.internal.CleanerJava25")
final class NettyCleanerJava25Substitution {
    @Substitute
    static boolean isSupported() {
        return false;
    }
}
