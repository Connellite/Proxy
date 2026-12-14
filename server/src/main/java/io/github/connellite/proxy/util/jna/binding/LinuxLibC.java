package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Library;
import com.sun.jna.Native;
import io.github.connellite.proxy.util.jna.cstruct.Statvfs;
import lombok.experimental.UtilityClass;

/**
 * libc subset. {@link #instance()} loads {@code c} on the first call, so call it only on Linux.
 */
public interface LinuxLibC extends Library {

    int statvfs(String path, Statvfs buf);

    static LinuxLibC instance() {
        return Loader.instance();
    }

    @UtilityClass
    final class Loader {

        private static volatile LinuxLibC instance;

        static LinuxLibC instance() {
            LinuxLibC loaded = instance;
            if (loaded == null) {
                synchronized (Loader.class) {
                    loaded = instance;
                    if (loaded == null) {
                        loaded = Native.load("c", LinuxLibC.class);
                        instance = loaded;
                    }
                }
            }
            return loaded;
        }
    }
}
