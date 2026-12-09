package io.github.connellite.proxy.util.jna;

import com.sun.jna.Structure;

/**
 * Linux {@code struct statvfs} for LP64 (x86_64 and aarch64). Only {@link #f_ffree} is read.
 */
@Structure.FieldOrder({
        "f_bsize",
        "f_frsize",
        "f_blocks",
        "f_bfree",
        "f_bavail",
        "f_files",
        "f_ffree",
        "f_favail",
        "f_fsid",
        "f_flag",
        "f_namemax",
        "__f_spare"
})
public class Statvfs extends Structure {

    public long f_bsize;
    public long f_frsize;
    public long f_blocks;
    public long f_bfree;
    public long f_bavail;
    public long f_files;
    public long f_ffree;
    public long f_favail;
    public long f_fsid;
    public long f_flag;
    public long f_namemax;
    public int[] __f_spare = new int[6];
}
