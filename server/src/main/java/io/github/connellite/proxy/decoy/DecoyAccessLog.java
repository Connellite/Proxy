package io.github.connellite.proxy.decoy;

import ch.qos.logback.classic.AsyncAppender;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.TimeBasedRollingPolicy;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Attach only to decoy.access so Spring Boot retains control of console and logging.file.*.
 */
@Component
final class DecoyAccessLog implements DisposableBean {
    static final String NAME = "decoy.access";

    private final Logger logger = (Logger) LoggerFactory.getLogger(NAME);
    private final AsyncAppender async = new AsyncAppender();

    DecoyAccessLog(@Value("${DECOY_LOG_DIR:${catalina.base:${user.dir}}/logs}") String directory) {
        LoggerContext context = logger.getLoggerContext();
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(context);
        encoder.setCharset(StandardCharsets.UTF_8);
        encoder.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} %replace(%msg){'[\\r\\n\\t]', ' '}%n");
        encoder.start();

        RollingFileAppender<ILoggingEvent> file = new RollingFileAppender<>() {
            @Override
            public void stop() {
                // AsyncAppender interrupts its worker on shutdown. Allow the rolling
                // policy to await its cleanup task even when the queue was empty.
                boolean interrupted = Thread.interrupted();
                try {
                    super.stop();
                } finally {
                    if (interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        };
        file.setContext(context);
        file.setName("DECOY_FILE");
        file.setEncoder(encoder);
        TimeBasedRollingPolicy<ILoggingEvent> policy = new TimeBasedRollingPolicy<>();
        policy.setContext(context);
        policy.setParent(file);
        policy.setFileNamePattern(Path.of(directory, "decoy_access_log.%d{yyyy-MM-dd}.txt").toString());
        policy.setMaxHistory(30);
        policy.setCleanHistoryOnStart(true);
        policy.start();
        file.setRollingPolicy(policy);
        file.start();
        if (!file.isStarted()) {
            policy.stop();
            throw new IllegalStateException("Cannot open decoy access log in " + directory);
        }

        async.setContext(context);
        async.setName("DECOY_ASYNC");
        async.setDiscardingThreshold(0);
        async.setMaxFlushTime(0);
        async.addAppender(file);
        async.start();
        if (logger.getLevel() == null) {
            logger.setLevel(Level.INFO);
        }
        logger.setAdditive(false);
        logger.addAppender(async);
    }

    @Override
    public void destroy() {
        logger.detachAppender(async);
        async.stop();
    }
}
