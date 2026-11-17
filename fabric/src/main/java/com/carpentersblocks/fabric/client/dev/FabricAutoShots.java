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
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            // Mod Menu's mod list, and our config screen as Mod Menu builds it (its own class, so Mod Menu stays optional)
            screens.put("mods", ModMenuScreens::mods);
            screens.put("config", ModMenuScreens::config);
        }
        // WTHIT reads Fabric's fluid storage from the render and server threads at once on the first block it looks at,
        // and the two threads deadlock on the class initialisation of FluidStorage and CauldronFluidContent. Loading
        // FluidStorage here, before either runs, keeps a scripted run from hanging.
        try {
            Class.forName("net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage");
        } catch (ClassNotFoundException ignored) {
            // no transfer API in this run
        }
        AutoShots shots = AutoShots.fromProperty(screens, FabricLoader.getInstance()::isModLoaded);
        if (shots != null) {
            ClientTickEvents.END_CLIENT_TICK.register(shots::tick);
        }
    }

    /** Kept apart from the rest so Mod Menu's classes load only when it is installed. */
    private static final class ModMenuScreens {

        static Screen mods(Screen parent) {
            return new com.terraformersmc.modmenu.gui.ModsScreen(parent);
        }

        static Screen config(Screen parent) {
            return new com.carpentersblocks.fabric.integration.ModMenuIntegration().getModConfigScreenFactory()
                    .create(parent);
        }
    }
}
