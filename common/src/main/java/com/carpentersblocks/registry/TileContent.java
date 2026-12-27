package com.carpentersblocks.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import java.util.function.BiConsumer;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.config.CBConfig;
import com.carpentersblocks.entity.CarpentersTileEntity;
import com.carpentersblocks.item.CarpentersTileItem;

/** Batch 10: the Carpenter's Tile, an entity placed by its item. */
public final class TileContent {

    public static EntityType<CarpentersTileEntity> CARPENTERS_TILE;
    public static Item CARPENTERS_TILE_ITEM;

    private TileContent() {}

    public static void registerEntityTypes(BiConsumer<Identifier, EntityType<?>> registrar) {
        if (CBConfig.enableTile) {
            Identifier id = CarpentersBlocks.id("carpenters_tile");
            // Tracked and updated like an item frame
            CARPENTERS_TILE = EntityType.Builder.<CarpentersTileEntity>of(CarpentersTileEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).eyeHeight(0.0F).clientTrackingRange(10).updateInterval(Integer.MAX_VALUE)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id));
            registrar.accept(id, CARPENTERS_TILE);
        }
    }

    public static void registerItems(BiConsumer<Identifier, Item> registrar) {
        if (CBConfig.enableTile) {
            CARPENTERS_TILE_ITEM = ModContent.item(registrar, "carpenters_tile",
                    CarpentersTileItem::new, new Item.Properties());
        }
    }
}
