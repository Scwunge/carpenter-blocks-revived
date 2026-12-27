package com.carpentersblocks.fabric.mixin.client;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the slope's item model type be registered. NeoForge has {@code RegisterItemModelsEvent} for this. */
@Mixin(ItemModels.class)
public interface ItemModelsAccessor {

    @Accessor("ID_MAPPER")
    static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>> carpentersblocks$idMapper() {
        throw new AssertionError();
    }
}
