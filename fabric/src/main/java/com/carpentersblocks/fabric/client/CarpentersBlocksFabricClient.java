package com.carpentersblocks.fabric.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.world.level.block.Block;

import com.carpentersblocks.client.CoverTint;
import com.carpentersblocks.client.SlopeSelectClient;
import com.carpentersblocks.client.entity.CarpentersTileRenderer;
import com.carpentersblocks.client.frame.ClientFrames;
import com.carpentersblocks.client.frame.SlopeItemModel;
import com.carpentersblocks.fabric.client.dev.FabricAutoShots;
import com.carpentersblocks.fabric.mixin.client.ItemModelsAccessor;
import com.carpentersblocks.registry.ModContent;
import com.carpentersblocks.registry.TileContent;

public class CarpentersBlocksFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        List<Block> blocks = ModContent.coverableBlocks();
        ClientFrames.registerAll();
        SlopeSelectClient.sender = ClientPlayNetworking::send;
        ColorProviderRegistry.BLOCK.register(CoverTint.INSTANCE, blocks.toArray(Block[]::new));
        ItemModelsAccessor.carpentersblocks$idMapper().put(SlopeItemModel.TYPE, SlopeItemModel.MAP_CODEC);
        if (TileContent.CARPENTERS_TILE != null) {
            EntityRendererRegistry.register(TileContent.CARPENTERS_TILE, CarpentersTileRenderer::new);
        }

        // Wrap every block-state model of the coverable blocks
        Set<Block> covered = new HashSet<>(blocks);
        ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, modelContext) ->
                covered.contains(modelContext.state().getBlock()) ? new FabricCoverModel(model) : model));

        FabricAutoShots.registerIfRequested();
    }
}
