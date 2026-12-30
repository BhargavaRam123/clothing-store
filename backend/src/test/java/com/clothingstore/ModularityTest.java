package com.clothingstore;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void modulesOnlyUseEachOthersPublicTypesAndHaveNoCycles() {
        ApplicationModules.of(ClothingStoreApplication.class).verify();
    }
}
