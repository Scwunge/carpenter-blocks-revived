package com.carpentersblocks.fabric.test;

import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;

import com.carpentersblocks.test.CBGameTests;

/**
 * Hands the common GameTests to Fabric: on the GameTest server run, and in dev so {@code /test} finds them. Fabric's
 * own {@code @GameTest} annotation would need the tests in Fabric-only code, so the test instances go into the world's
 * registries as they are set up instead.
 */
public final class FabricGameTests {

    private FabricGameTests() {}

    public static void register() {
        if (System.getProperty("fabric-api.gametest") == null && !FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        CBGameTests.registerFunctions((id, function) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, id, function));
        DynamicRegistrySetupCallback.EVENT.register(view -> view.<TestEnvironmentDefinition<?>>getOptional(
                Registries.TEST_ENVIRONMENT).ifPresent(environments -> view.<GameTestInstance>getOptional(
                        Registries.TEST_INSTANCE).ifPresent(instances -> CBGameTests.registerInstances(
                                (id, environment) -> Registry.registerForHolder(environments, id, environment),
                                (id, instance) -> Registry.register(instances, id, instance)))));
    }
}
