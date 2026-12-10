package com.carpentersblocks.neoforge.client;

import java.util.Map;

import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterItemModelsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

import com.carpentersblocks.client.CoverTint;
import com.carpentersblocks.client.SlopeSelectClient;
import com.carpentersblocks.client.entity.CarpentersTileRenderer;
import com.carpentersblocks.client.frame.ClientFrames;
import com.carpentersblocks.client.frame.Quads;
import com.carpentersblocks.client.frame.SlopeItemModel;
import com.carpentersblocks.registry.ModContent;
import com.carpentersblocks.registry.TileContent;

public final class CarpentersBlocksNeoForgeClient {

    private CarpentersBlocksNeoForgeClient() {}

    public static void init(IEventBus modBus) {
        // Blocks exist only after registration, so code-built frames are registered at client setup
        modBus.addListener((FMLClientSetupEvent event) -> {
            ClientFrames.registerAll();
            // A model part chooses its own chunk layer here
            Quads.partLayer = (part, state) -> part.getRenderType(state);
        });
        modBus.addListener(CarpentersBlocksNeoForgeClient::wrapModels);
        modBus.addListener(CarpentersBlocksNeoForgeClient::registerColors);
        modBus.addListener((RegisterItemModelsEvent event) ->
                event.register(SlopeItemModel.TYPE, SlopeItemModel.MAP_CODEC));
        modBus.addListener(CarpentersBlocksNeoForgeClient::registerRenderers);
        SlopeSelectClient.sender = ClientPacketDistributor::sendToServer;
        // NeoForge's own screen edits the startup config; it names options from carpentersblocks.configuration.*
        ModLoadingContext.get().getActiveContainer().registerExtensionPoint(IConfigScreenFactory.class,
                ConfigurationScreen::new);
        NeoForge.EVENT_BUS.addListener(CarpentersBlocksNeoForgeClient::onScroll);
        com.carpentersblocks.neoforge.client.dev.NeoForgeAutoShots.registerIfRequested();
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (TileContent.CARPENTERS_TILE != null) {
            event.registerEntityRenderer(TileContent.CARPENTERS_TILE, CarpentersTileRenderer::new);
        }
    }

    /** Slope select: scrolling while sneaking with a slope in hand changes its kind instead of the hotbar slot. */
    private static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (SlopeSelectClient.onScroll(event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    /** Wraps every block-state model of the coverable blocks. */
    private static void wrapModels(ModelEvent.ModifyBakingResult event) {
        Map<BlockState, BlockStateModel> models = event.getBakingResult().blockStateModels();
        for (Block block : ModContent.coverableBlocks()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BlockStateModel model = models.get(state);
                if (model != null && !(model instanceof NeoForgeCoverModel)) {
                    models.put(state, new NeoForgeCoverModel(model));
                }
            }
        }
    }

    private static void registerColors(RegisterColorHandlersEvent.Block event) {
        event.register(CoverTint.INSTANCE, ModContent.coverableBlocks().toArray(Block[]::new));
    }
}
