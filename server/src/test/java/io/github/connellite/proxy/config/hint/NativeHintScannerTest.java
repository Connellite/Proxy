package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;

import java.io.File;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static org.assertj.core.api.Assertions.assertThat;

class NativeHintScannerTest {
    private static final String EDEC = "org.bouncycastle.jcajce.provider.asymmetric.edec";

    @Test
    void discoversTheEntireRuntimeViewOfMultiReleasePackage() throws Exception {
        var scanner = new NativeHintScanner(getClass().getClassLoader());
        var location = BouncyCastleProvider.class.getProtectionDomain().getCodeSource().getLocation();
        try (var jar = new JarFile(new File(location.toURI()), false, JarFile.OPEN_READ, JarFile.runtimeVersion())) {
            String prefix = EDEC.replace('.', '/') + "/";
            var expected = jar.versionedStream().map(JarEntry::getName)
                    .filter(name -> name.startsWith(prefix) && name.endsWith(".class"))
                    .filter(name -> !name.endsWith("/package-info.class"))
                    .map(name -> name.substring(0, name.length() - ".class".length()).replace('/', '.'))
                    .toList();
            assertThat(scanner.findAllTypes(EDEC)).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    void registersOnlySelectedBouncyCastleFamiliesForTlsAndSshd() {
        var loader = getClass().getClassLoader();
        var hints = new RuntimeHints();
        new TlsNativeConfiguration.Hints().registerHints(hints, loader);
        new SshdNativeConfiguration.Hints().registerHints(hints, loader);

        assertThat(hints.reflection().typeHints().map(hint -> hint.getType().getName()))
                .contains(EDEC + ".KeyFactorySpi$Ed25519", EDEC + ".KeyAgreementSpi$X25519",
                        EDEC + ".KeyPairGeneratorSpi$EdDSA", "org.bouncycastle.jcajce.provider.digest.SHA256$Digest")
                .doesNotContain(EDEC + ".SignatureSpi$Ed25519");
    }
}
#endif
