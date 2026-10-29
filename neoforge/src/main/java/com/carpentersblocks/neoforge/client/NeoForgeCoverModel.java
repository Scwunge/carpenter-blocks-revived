package com.carpentersblocks.neoforge.client;

import java.util.List;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;

import com.carpentersblocks.client.CoverModel;

/** NeoForge model that draws the frame re-textured with its covers. */
public class NeoForgeCoverModel extends DelegateBlockStateModel {

    /** Seeds the random when NeoForge asks for flags without one. */
    private static final long FLAGS_SEED = 42L;

    private final CoverModel cover;

    public NeoForgeCoverModel(BlockStateModel frame) {
        super(frame);
        this.cover = new CoverModel(frame);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
            List<BlockStateModelPart> parts) {
        parts.add(cover.part(level, pos, state, random));
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return cover.particleMaterial(level, pos, state);
    }

    @Override
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return cover.part(level, pos, state, RandomSource.create(FLAGS_SEED)).materialFlags();
    }
}
