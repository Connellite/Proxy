package io.github.connellite.proxy.util.jna;

import io.github.connellite.proxy.util.RuntimeEnvironment;
import io.github.connellite.proxy.util.jna.binding.LinuxLibC;
import io.github.connellite.proxy.util.jna.cstruct.Statvfs;
import lombok.experimental.UtilityClass;

import java.nio.file.Path;

/**
 * Free inodes as a percent of {@code f_files} on the filesystem that contains a path.
 * Anything other than Linux, and a failed call, is {@code -1}.
 */
@UtilityClass
public final class LinuxStatvfs {

    public static double freePercent(Path path) {
        if (!RuntimeEnvironment.isLinux() || path == null) {
            return -1;
        }
        try {
            Statvfs buf = new Statvfs();
            if (LinuxLibC.instance().statvfs(path.toAbsolutePath().toString(), buf) != 0) {
                return -1;
            }
            long free = buf.f_ffree;
            long total = buf.f_files;
            if (free < 0 || total <= 0) {
                return -1;
            }
            return Math.min(100, free * 100.0 / total);
        } catch (Throwable ignored) {
            return -1;
        }
    }
}
