package io.github.connellite.proxy.proxy.ssh;

import org.apache.sshd.common.Factory;
import org.apache.sshd.common.FactoryManager;
import org.apache.sshd.common.io.IoServiceFactory;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.util.threads.CloseableExecutorService;

/** Builds {@link PinningNio2ServiceFactory} instead of the stock NIO2 factory. */
final class PinningNio2ServiceFactoryFactory extends Nio2ServiceFactoryFactory {

    PinningNio2ServiceFactoryFactory(Factory<CloseableExecutorService> executors) {
        super(executors);
    }

    @Override
    public IoServiceFactory create(FactoryManager manager) {
        return new PinningNio2ServiceFactory(manager, newExecutor(), newExecutor());
    }
}
