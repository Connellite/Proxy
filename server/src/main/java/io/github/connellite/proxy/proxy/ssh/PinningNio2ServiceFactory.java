package io.github.connellite.proxy.proxy.ssh;

import org.apache.sshd.common.FactoryManager;
import org.apache.sshd.common.io.IoConnector;
import org.apache.sshd.common.io.IoHandler;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactory;
import org.apache.sshd.common.util.threads.CloseableExecutorService;

import java.lang.reflect.Field;
import java.nio.channels.AsynchronousChannelGroup;

/**
 * Same NIO2 service as Apache SSHD, with {@link PinningNio2Connector} for outbound connects.
 * The channel group and resume pool are private on the base class.
 */
final class PinningNio2ServiceFactory extends Nio2ServiceFactory {

    PinningNio2ServiceFactory(FactoryManager manager, CloseableExecutorService service,
                              CloseableExecutorService resumeTasks) {
        super(manager, service, resumeTasks);
    }

    @Override
    public IoConnector createConnector(IoHandler handler) {
        return autowireCreatedService(new PinningNio2Connector(
                this,
                getFactoryManager(),
                handler,
                channelGroup(),
                resumeTasks()));
    }

    private AsynchronousChannelGroup channelGroup() {
        return (AsynchronousChannelGroup) field("group");
    }

    private CloseableExecutorService resumeTasks() {
        return (CloseableExecutorService) field("resuming");
    }

    private Object field(String name) {
        try {
            Field field = Nio2ServiceFactory.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(this);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot read Nio2ServiceFactory." + name, ex);
        }
    }
}
