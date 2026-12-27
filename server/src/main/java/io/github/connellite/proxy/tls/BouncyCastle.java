package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.util.RuntimeEnvironment;
import lombok.experimental.UtilityClass;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.security.Provider;
import java.security.Security;

@UtilityClass
public final class BouncyCastle {

    public static synchronized Provider provider() {
        Provider provider = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME);
        // Native Image authenticates JCE providers during image creation in BouncyCastleFeature.
        if (provider == null && !RuntimeEnvironment.isNativeImage()) {
            Security.addProvider(new BouncyCastleProvider());
            // Another class loader may have registered BC first.
            provider = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME);
        }
        if (provider == null) {
            throw new IllegalStateException("Bouncy Castle provider is not registered");
        }
        return provider;
    }

    public static synchronized void releaseWebAppProvider(Provider provider) {
        // Security is JVM-wide. A provider from a stopped WAR cannot load more classes on redeploy.
        if (provider.getClass().getClassLoader() == BouncyCastle.class.getClassLoader()
                && Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == provider) {
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME);
        }
    }
}
