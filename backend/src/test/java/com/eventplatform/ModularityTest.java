package com.eventplatform;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void verifiesCleanSpringModulithStructure() {
        ApplicationModules modules = ApplicationModules.of(EventPlatformApplication.class);
        modules.forEach(m -> System.out.println("Module: " + m.getDisplayName() + " (" + m.getBasePackage() + ")"));
        // Prints discovered modules and checks for illegal cyclic dependencies
        modules.verify();
    }
}
