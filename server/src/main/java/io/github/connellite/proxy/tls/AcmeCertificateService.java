package io.github.connellite.proxy.tls;

#if SPRING_BOOT_3
import jakarta.annotation.PreDestroy;
#else
import javax.annotation.PreDestroy;
#endif
import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.repository.RelayRouteRepository;
import io.github.connellite.proxy.repository.SiteCertificateRepository;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.site.SiteCatalog;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.shredzone.acme4j.Account;
import org.shredzone.acme4j.AccountBuilder;
import org.shredzone.acme4j.Authorization;
import org.shredzone.acme4j.Certificate;
import org.shredzone.acme4j.Order;
import org.shredzone.acme4j.Problem;
import org.shredzone.acme4j.Session;
import org.shredzone.acme4j.Status;
import org.shredzone.acme4j.challenge.Http01Challenge;
import org.shredzone.acme4j.util.KeyPairUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Orders and renews the server certificate and the certificates of ACME sites from any RFC 8555
 * directory using HTTP-01. All of them share one account.
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(20)
public class AcmeCertificateService implements ApplicationRunner {

    private static final URI LETS_ENCRYPT_DIRECTORY = URI.create("https://acme-v02.api.letsencrypt.org/directory");
    private static final Duration TIMEOUT = Duration.ofMinutes(2);
    private static final long TWELVE_HOURS_MS = 12L * 60 * 60 * 1000;
    private static final String ACME_DIRECTORY = "acme";
    private static final String ACCOUNT_KEY_FILE = "account.key";
    private static final String SITES_DIRECTORY = "sites";

    private final SettingsService settingsService;
    private final TlsService tlsService;
    private final ProxyServerManager proxyServerManager;
    private final AcmeHttp01Server http01Server;
    private final RelayRouteRepository routes;
    private final SiteCertificateRepository siteCertificates;
    private final SiteCatalog siteCatalog;
    private final Path dataDir;

    /**
     * Not a daemon thread. A daemon created while the native image is built does not survive into
     * the running process, and a failed daemon task can die without reaching the application log.
     */
    private final ExecutorService orders = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "acme-order");
        thread.setDaemon(false);
        return thread;
    });

    private final AtomicInteger pendingOrders = new AtomicInteger();
    private final Set<Long> siteOrders = ConcurrentHashMap.newKeySet();
    private final Map<Long, String> siteErrors = new ConcurrentHashMap<>();

    public AcmeCertificateService(SettingsService settingsService,
                                  TlsService tlsService,
                                  ProxyServerManager proxyServerManager,
                                  AcmeHttp01Server http01Server,
                                  RelayRouteRepository routes,
                                  SiteCertificateRepository siteCertificates,
                                  SiteCatalog siteCatalog,
                                  @Qualifier("dataDir") Path dataDir) {
        this.settingsService = settingsService;
        this.tlsService = tlsService;
        this.proxyServerManager = proxyServerManager;
        this.http01Server = http01Server;
        this.routes = routes;
        this.siteCertificates = siteCertificates;
        this.siteCatalog = siteCatalog;
        this.dataDir = dataDir;
    }

    /** Empty or blank means Let's Encrypt production. */
    public static URI directoryUri(String configured) {
        String trimmed = StringUtils.trimToNull(configured);
        if (trimmed == null) {
            return LETS_ENCRYPT_DIRECTORY;
        }
        URI uri = URI.create(trimmed);
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
            throw new IllegalArgumentException("ACME directory URL must be http or https");
        }
        if (uri.getHost() == null) {
            throw new IllegalArgumentException("ACME directory URL must be http or https");
        }
        return uri;
    }

    public static String directoryKey(String configured) {
        return directoryUri(configured).normalize().toString();
    }

    @Override
    public void run(ApplicationArguments args) {
        orderInBackground();
        orderSitesInBackground();
    }

    @Scheduled(fixedDelay = TWELVE_HOURS_MS, initialDelay = TWELVE_HOURS_MS)
    public void scheduledOrder() {
        orderInBackground();
        orderSitesInBackground();
    }

    /** Returns immediately. The order runs on the ACME thread. */
    public void orderInBackground() {
        submit(this::orderIfNeeded);
    }

    /** Checks every ACME site and orders the ones that are missing or close to expiry. */
    public void orderSitesInBackground() {
        submit(() -> {
            for (Long routeId : siteCertificates.findRouteIdsBySource(SiteCertificateSource.ACME)) {
                orderSite(routeId, false);
            }
        });
    }

    /** {@code force} orders even when the current certificate is still good. */
    public void orderSiteInBackground(long routeId, boolean force) {
        log.info("ACME order queued for site id {} (force={})", routeId, force);
        siteOrders.add(routeId);
        try {
            submit(() -> {
                try {
                    orderSite(routeId, force);
                } catch (Throwable ex) {
                    siteErrors.put(routeId, StringUtils.defaultIfBlank(ex.getMessage(), ex.getClass().getSimpleName()));
                    log.error("ACME order for site id {} failed", routeId, ex);
                } finally {
                    siteOrders.remove(routeId);
                }
            });
        } catch (RuntimeException ex) {
            siteOrders.remove(routeId);
            throw ex;
        }
    }

    /** True from the moment an order is queued until its check or issuance ends. */
    public boolean isOrdering() {
        return pendingOrders.get() > 0;
    }

    public boolean isOrdering(long routeId) {
        return siteOrders.contains(routeId);
    }

    /** Why the last order of this site failed; {@code null} after a success. */
    public String siteError(long routeId) {
        return siteErrors.get(routeId);
    }

    /**
     * Orders run one at a time on one thread. Port 80 stays bound while any is queued,
     * so the HTTP-01 listener does not flap between the certificates of several sites.
     */
    private void submit(Runnable work) {
        pendingOrders.incrementAndGet();
        try {
            orders.execute(() -> {
                try {
                    work.run();
                } catch (Throwable ex) {
                    log.error("ACME task failed", ex);
                } finally {
                    if (pendingOrders.decrementAndGet() == 0) {
                        http01Server.stop();
                    }
                }
            });
        } catch (RejectedExecutionException ex) {
            pendingOrders.decrementAndGet();
            throw ex;
        }
    }

    /** Forgets the registered account: the next order registers a new key with the directory. */
    public void resetAccount() throws IOException {
        if (isOrdering()) {
            throw new IllegalStateException("An ACME order is in progress, try again when it finishes");
        }
        AppSettings settings = settingsService.get();
        settings.setAcmeAccountUrl(null);
        settingsService.save(settings);
        Files.deleteIfExists(dataDir.resolve(ACME_DIRECTORY).resolve(ACCOUNT_KEY_FILE));
        log.info("ACME account reset");
    }

    @PreDestroy
    public void shutdown() {
        orders.shutdownNow();
        http01Server.stop();
    }

    private void orderIfNeeded() {
        AppSettings settings = settingsService.get();
        if (!settings.isAcmeEnabled() || !needsOrder(settings)) {
            return;
        }
        try {
            issue(settingsService.get());
        } catch (Exception ex) {
            log.error("ACME order failed", ex);
        }
    }

    private boolean needsOrder(AppSettings settings) {
        TlsStatus status = tlsService.status(settings);
        if (!status.isValidCert() || !status.isValidChain() || !tlsService.coversServerName(settings)) {
            return true;
        }
        return expiresSoon(status, settings);
    }

    private static boolean expiresSoon(TlsStatus status, AppSettings settings) {
        Instant notAfter = status.getNotAfter();
        if (notAfter == null) {
            return true;
        }
        int days = settings.getAcmeRenewWithinDays();
        if (days < 1) {
            days = 30;
        }
        return !notAfter.isAfter(Instant.now().plus(Duration.ofDays(days)));
    }

    private void issue(AppSettings settings) throws Exception {
        String domain = StringUtils.trimToNull(settings.getHttpsServerName());
        if (domain == null) {
            throw new IllegalArgumentException("ACME requires a DNS server name");
        }
        Path directory = dataDir.resolve(ACME_DIRECTORY);
        order(settings, domain, directory);
        AppSettings current = settingsService.get();
        current.setHttpsCertificatePath(directory.resolve("cert.pem").toAbsolutePath().toString());
        current.setHttpsCertificateChain(null);
        current.setHttpsPrivateKeyPath(directory.resolve("key.pem").toAbsolutePath().toString());
        current.setHttpsPrivateKey(null);
        settingsService.save(current);
        proxyServerManager.restart();
        log.info("ACME certificate installed for {}", domain);
    }

    /**
     * A site certificate goes to {@code acme/sites/<name>/}. Only the site catalog reloads: the other
     * sites and listeners keep their connections.
     */
    private void orderSite(long routeId, boolean force) {
        RelayRoute route = routes.findById(routeId).orElse(null);
        SiteCertificate certificate = siteCertificates.findByRoute_Id(routeId).orElse(null);
        if (route == null || route.getMode() != RelayRouteMode.HTTPS
                || certificate == null || certificate.getSource() != SiteCertificateSource.ACME) {
            String reason = "Site " + routeId + " is not an ACME site";
            siteErrors.put(routeId, reason);
            log.warn(reason);
            return;
        }
        String domain = route.getName();
        log.info("ACME order starting for site {}", domain);
        AppSettings settings = settingsService.get();
        if (!force && (!route.isEnabled() || !needsSiteOrder(domain, certificate, settings))) {
            return;
        }
        try {
            if (!settings.isAcmeTermsAccepted()) {
                throw new IllegalStateException("Accept the ACME terms on the Encryption page first");
            }
            if (InetAddresses.isInetAddress(domain)) {
                throw new IllegalArgumentException("ACME http-01 requires a DNS name, not an IP address");
            }
            Path directory = dataDir.resolve(ACME_DIRECTORY).resolve(SITES_DIRECTORY).resolve(domain);
            order(settings, domain, directory);
            SiteCertificate current = siteCertificates.findByRoute_Id(routeId).orElse(null);
            if (current == null || current.getSource() != SiteCertificateSource.ACME) {
                log.info("Site {} left ACME during the order; the issued files are not used", domain);
                return;
            }
            current.setCertificatePath(directory.resolve("cert.pem").toAbsolutePath().toString());
            current.setCertificateChain(null);
            current.setPrivateKeyPath(directory.resolve("key.pem").toAbsolutePath().toString());
            current.setPrivateKey(null);
            siteCertificates.save(current);
            siteErrors.remove(routeId);
            siteCatalog.reload();
            log.info("ACME certificate installed for site {}", domain);
        } catch (Exception ex) {
            String message = StringUtils.defaultIfBlank(ex.getMessage(), ex.getClass().getSimpleName());
            siteErrors.put(routeId, message);
            log.error("ACME order for site {} failed", domain, ex);
        }
    }

    private static boolean needsSiteOrder(String domain, SiteCertificate certificate, AppSettings settings) {
        try {
            byte[] chain = TlsService.readCertificateChain(certificate.getCertificateChain(), certificate.getCertificatePath());
            byte[] key = TlsService.readPrivateKey(certificate.getPrivateKey(), certificate.getPrivateKeyPath());
            if (chain.length == 0 || key.length == 0) {
                return true;
            }
            TlsStatus status = TlsCertificateValidator.validate(chain, key, domain).status();
            if (!status.isValidPair() || !status.isValidChain()
                    || !TlsCertificateValidator.nameMatches(TlsCertificateValidator.parseCertificates(chain).get(0), domain)) {
                return true;
            }
            return expiresSoon(status, settings);
        } catch (Exception ex) {
            return true;
        }
    }

    /** Account, order and HTTP-01 shared by the server certificate and the sites; writes cert.pem and key.pem. */
    private void order(AppSettings settings, String domain, Path directory) throws Exception {
        Path acme = dataDir.resolve(ACME_DIRECTORY);
        Files.createDirectories(directory);
        KeyPair accountKey = loadOrCreateAccountKey(acme);
        Session session = new Session(directoryUri(settings.getAcmeDirectoryUrl()));
        Account account = loginOrRegister(session, accountKey, settings);
        Order order = account.newOrder().domains(domain).create();
        for (Authorization authorization : order.getAuthorizations()) {
            if (authorization.getStatus() == Status.VALID) {
                continue;
            }
            Http01Challenge challenge = authorization.findChallenge(Http01Challenge.class)
                    .orElseThrow(() -> new IllegalStateException("HTTP-01 challenge is not offered"));
            http01Server.prepare(challenge.getToken(), challenge.getAuthorization());
            http01Server.start(StringUtils.defaultIfBlank(settings.getAcmeHttpBindHost(), "0.0.0.0"));
            challenge.trigger();
            Status challengeStatus = challenge.waitForCompletion(TIMEOUT);
            if (challengeStatus != Status.VALID) {
                throw new IllegalStateException("HTTP-01 challenge failed: " + detail(challenge.getError(), challengeStatus));
            }
        }
        Status readyStatus = order.waitUntilReady(TIMEOUT);
        if (readyStatus != Status.READY && readyStatus != Status.VALID) {
            throw new IllegalStateException("ACME order failed: " + detail(order.getError(), readyStatus));
        }
        KeyPair domainKey = KeyPairUtils.createECKeyPair("secp256r1");
        order.execute(domainKey, csr -> csr.addDomain(domain));
        Status orderStatus = order.waitForCompletion(TIMEOUT);
        if (orderStatus != Status.VALID) {
            throw new IllegalStateException("ACME order failed: " + detail(order.getError(), orderStatus));
        }
        writeMaterial(directory, domainKey, order.getCertificate());
    }

    private Account loginOrRegister(Session session, KeyPair accountKey, AppSettings settings) throws Exception {
        String location = StringUtils.trimToNull(settings.getAcmeAccountUrl());
        if (location != null) {
            try {
                return session.login(URI.create(location).toURL(), accountKey).getAccount();
            } catch (Exception ex) {
                log.warn("Stored ACME account could not be used, registering again", ex);
            }
        }
        AccountBuilder builder = new AccountBuilder()
                .agreeToTermsOfService()
                .useKeyPair(accountKey);
        String email = StringUtils.trimToNull(settings.getAcmeContactEmail());
        if (email != null) {
            builder.addEmail(email);
        }
        Account account = builder.create(session);
        if (account.getLocation() != null) {
            AppSettings current = settingsService.get();
            current.setAcmeAccountUrl(account.getLocation().toString());
            settingsService.save(current);
        }
        return account;
    }

    private static KeyPair loadOrCreateAccountKey(Path directory) throws Exception {
        Path accountFile = directory.resolve(ACCOUNT_KEY_FILE);
        if (Files.isRegularFile(accountFile)) {
            try (Reader reader = Files.newBufferedReader(accountFile, StandardCharsets.UTF_8)) {
                return KeyPairUtils.readKeyPair(reader);
            }
        }
        KeyPair created = KeyPairUtils.createECKeyPair("secp256r1");
        Path temporary = directory.resolve("account.key.tmp");
        try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
            KeyPairUtils.writeKeyPair(created, writer);
        }
        moveReplacing(temporary, accountFile);
        return created;
    }

    private static void writeMaterial(Path directory, KeyPair domainKey, Certificate certificate) throws Exception {
        Path certificateTemporary = directory.resolve("cert.pem.tmp");
        Path keyTemporary = directory.resolve("key.pem.tmp");
        try (Writer writer = Files.newBufferedWriter(certificateTemporary, StandardCharsets.UTF_8)) {
            certificate.writeCertificate(writer);
        }
        try (Writer writer = Files.newBufferedWriter(keyTemporary, StandardCharsets.UTF_8)) {
            KeyPairUtils.writeKeyPair(domainKey, writer);
        }
        moveReplacing(keyTemporary, directory.resolve("key.pem"));
        moveReplacing(certificateTemporary, directory.resolve("cert.pem"));
    }

    static void moveReplacing(Path source, Path target) throws Exception {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            try {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveFailed) {
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(source);
                log.warn("Replacing {} fell back to copy and delete", target, moveFailed);
            }
        }
    }

    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    private static String detail(Optional<Problem> problem, Status status) {
        return problem.map(Problem::toString).orElse(status.name());
    }
}
