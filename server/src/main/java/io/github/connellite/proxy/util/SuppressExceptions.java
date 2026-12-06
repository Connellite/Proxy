package io.github.connellite.proxy.util;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.Callable;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

@Slf4j
@UtilityClass
public class SuppressExceptions {

    public static <T> T call(Callable<? extends T> callable, T fallback) {
        if (callable == null) {
            return fallback;
        }
        try {
            return callable.call();
        } catch (Throwable ex) {
            log.warn("{}", ex.toString());
            return fallback;
        }
    }

    /** A failed call returns {@code null}. */
    public static <T> T call(Callable<T> callable) {
        return call(callable, null);
    }

    /** A failed call returns {@code 0}. */
    public static int call(IntSupplier supplier) {
        if (supplier == null) {
            return 0;
        }
        try {
            return supplier.getAsInt();
        } catch (Throwable ex) {
            log.warn("{}", ex.toString());
            return 0;
        }
    }

    /** A failed call returns {@code 0}. */
    public static long call(LongSupplier supplier) {
        if (supplier == null) {
            return 0;
        }
        try {
            return supplier.getAsLong();
        } catch (Throwable ex) {
            log.warn("{}", ex.toString());
            return 0;
        }
    }

    /** A failed call returns {@code 0}. */
    public static double call(DoubleSupplier supplier) {
        if (supplier == null) {
            return 0;
        }
        try {
            return supplier.getAsDouble();
        } catch (Throwable ex) {
            log.warn("{}", ex.toString());
            return 0;
        }
    }
}
