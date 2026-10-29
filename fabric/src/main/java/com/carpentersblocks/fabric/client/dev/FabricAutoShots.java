package com.carpentersblocks.fabric.client.dev;

import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

import com.carpentersblocks.client.dev.AutoShots;

/** Dev-only: runs an {@link AutoShots} script when one is given. */
public final class FabricAutoShots {

    private FabricAutoShots() {}

    public static void registerIfRequested() {
        Map<String, UnaryOperator<Screen>> screens = new HashMap<>();
        // Mod Menu's "mods" and "config" screens come back with its 26.1 release
        AutoShots shots = AutoShots.fromProperty(screens, FabricLoader.getInstance()::isModLoaded);
        if (shots != null) {
            ClientTickEvents.END_CLIENT_TICK.register(shots::tick);
        }
    }
}
