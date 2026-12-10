package com.carpentersblocks.registry;

import java.util.function.BiConsumer;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import com.carpentersblocks.block.barrier.CarpentersBarrierBlock;
import com.carpentersblocks.block.barrier.CarpentersGateBlock;
import com.carpentersblocks.block.coverable.CoverableBlock;
import com.carpentersblocks.config.CBConfig;

/** Batch 4: the Carpenter's Barrier and Gate. */
public final class BarrierContent {

    public static CarpentersBarrierBlock CARPENTERS_BARRIER;
    public static CarpentersGateBlock CARPENTERS_GATE;

    private BarrierContent() {}

    public static void registerBlocks(BiConsumer<Identifier, Block> registrar) {
        if (CBConfig.enableBarrier) {
            CARPENTERS_BARRIER = ModContent.block(registrar, "carpenters_barrier",
                    CarpentersBarrierBlock::new, CoverableBlock.baseProperties(), true);
        }
        if (CBConfig.enableGate) {
            CARPENTERS_GATE = ModContent.block(registrar, "carpenters_gate",
                    CarpentersGateBlock::new, CoverableBlock.baseProperties(), true);
        }
    }
}
