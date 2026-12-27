package com.carpentersblocks;

import net.minecraft.resources.Identifier;

public final class CarpentersBlocks {

    public static final String MOD_ID = "carpentersblocks";

    private CarpentersBlocks() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
