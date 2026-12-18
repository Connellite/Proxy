package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Library;
import io.github.connellite.proxy.util.jna.cstruct.Statvfs;

/**
 * libc subset. {@link #instance()} loads {@code c} on the first call, so call it only on Linux.
 */
public interface LinuxLibC extends Library {

    LibraryLoader<LinuxLibC> LIB_C = new LibraryLoader<>("c", LinuxLibC.class);

    static LinuxLibC instance() {
        return LIB_C.instance();
    }

    int statvfs(String path, Statvfs buf);

    /**
     * {@code setsockopt}. {@code optval} is the option bytes; the return is 0, or -1 with errno in
     * {@link com.sun.jna.Native#getLastError()}.
     */
    int setsockopt(int fd, int level, int option, byte[] value, int valueLength);

}
