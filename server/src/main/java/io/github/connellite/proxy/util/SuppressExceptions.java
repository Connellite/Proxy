package io.github.connellite.proxy.util;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.Callable;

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
}
