package io.github.connellite.proxy.util;

import lombok.experimental.UtilityClass;

import java.util.concurrent.Callable;

@UtilityClass
public class SuppressExceptions {

    public static <T> T call(Callable<? extends T> callable, T fallback) {
        if (callable == null) {
            return fallback;
        }
        try {
            return callable.call();
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
