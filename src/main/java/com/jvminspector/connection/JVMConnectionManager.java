package com.jvminspector.connection;

import com.sun.tools.attach.AttachNotSupportedException;
import com.sun.tools.attach.VirtualMachine;

import javax.management.remote.JMXConnector;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;
import java.io.IOException;

public class JVMConnectionManager {

    private static final String LOCAL_CONNECTOR_ADDRESS =
            "com.sun.management.jmxremote.localConnectorAddress";

    public JMXConnector connect(long pid)
            throws AttachNotSupportedException, IOException {

        LoopbackRmiSocketFactory.install();

        VirtualMachine virtualMachine =
                VirtualMachine.attach(Long.toString(pid));

        String address;

        try {
            address = virtualMachine.getAgentProperties()
                    .getProperty(LOCAL_CONNECTOR_ADDRESS);

            if (address == null || address.isBlank()) {
                address = virtualMachine.startLocalManagementAgent();
            }

            if (address == null || address.isBlank()) {
                throw new IOException(
                        "Target JVM did not provide a local JMX address."
                );
            }
        } finally {
            virtualMachine.detach();
        }

        return JMXConnectorFactory.connect(new JMXServiceURL(address));
    }
}
