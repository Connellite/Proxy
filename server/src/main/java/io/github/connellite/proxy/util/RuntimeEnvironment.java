package io.github.connellite.proxy.util;

import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.SystemUtils;

import java.awt.GraphicsEnvironment;

@UtilityClass
public final class RuntimeEnvironment {

    /**
     * Same key {@code org.graalvm.nativeimage.ImageInfo} reads. The SDK jar is {@code provided}
     * and is not on the Tomcat or plain-JVM classpath, so the class itself must not be referenced.
     */
    private static final String IMAGE_CODE_PROPERTY = "org.graalvm.nativeimage.imagecode";

    public static boolean isLinux() {
        return SystemUtils.IS_OS_LINUX;
    }

    public static boolean isWindows() {
        return SystemUtils.IS_OS_WINDOWS;
    }

    public static boolean isNativeImage() {
        return "runtime".equals(System.getProperty(IMAGE_CODE_PROPERTY));
    }

    public static boolean isHeadless() {
        try {
            return GraphicsEnvironment.isHeadless();
        } catch (Throwable ex) {
            // Catch Throwable (not Exception): AWT/JNI can throw Error subclasses
            // like NoSuchMethodError under GraalVM native — those would bypass catch (Exception)
            // and abort Spring Boot startup. Treat any AWT probe failure as headless.
            return true;
        }
    }
}
