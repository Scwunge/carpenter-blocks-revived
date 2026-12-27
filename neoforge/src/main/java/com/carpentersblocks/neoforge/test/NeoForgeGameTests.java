package com.carpentersblocks.neoforge.test;

import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.test.CBGameTests;

/** Hands the common GameTests to NeoForge, only when GameTests are enabled (dev runs). */
@EventBusSubscriber(modid = CarpentersBlocks.MOD_ID)
public final class NeoForgeGameTests {

    private NeoForgeGameTests() {}

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        if (GameTestHooks.isGametestEnabled()) {
            event.register(Registries.TEST_FUNCTION, helper -> CBGameTests.registerFunctions(helper::register));
        }
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        CBGameTests.registerInstances(event::registerEnvironment, event::registerTest);
    }
}
