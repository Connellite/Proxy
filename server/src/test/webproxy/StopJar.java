import com.sun.tools.attach.VirtualMachine;

import javax.management.ObjectName;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;

// Windows process termination skips shutdown hooks. Ask the test JAR to close Spring first.
class StopJar {
    public static void main(String[] args) throws Exception {
        VirtualMachine vm = VirtualMachine.attach(args[0]);
        try {
            var url = new JMXServiceURL(vm.startLocalManagementAgent());
            try (var connection = JMXConnectorFactory.connect(url)) {
                var name = new ObjectName("org.springframework.boot:type=Admin,name=SpringApplication");
                connection.getMBeanServerConnection().invoke(name, "shutdown", new Object[0], new String[0]);
            }
        } finally {
            vm.detach();
        }
    }
}
