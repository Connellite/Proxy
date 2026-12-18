package io.github.connellite.proxy.util.jna;

import com.sun.jna.Native;

public final class Win32Failure extends IllegalStateException {
    public Win32Failure(String operation) {
        super(operation + " failed, Win32 error " + Native.getLastError());
    }
}