package com.jvminspector.discovery;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;

import java.util.List;

public class JVMProcessDiscovery {

    public List<VirtualMachineDescriptor> discover(boolean includeSelf){
        String ownPid = Long.toString(ProcessHandle.current().pid());

        return VirtualMachine.list()
                .stream()
                .filter(process -> includeSelf || !process.id().equals(ownPid))
                .toList();
    }
}