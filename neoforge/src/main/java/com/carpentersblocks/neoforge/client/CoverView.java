package com.carpentersblocks.neoforge.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.block.coverable.CoverableBlock;

/**
 * The world as a cover's own model should see it from a frame: the frame's spot holds the cover, and neighbouring
 * full-cube frames hold their base covers. Connected textures that read block states straight from the world,
 * rather than through {@code getAppearance}, then join covered blocks up as they would the real ones.
 */
final class CoverView implements BlockAndTintGetter {

    private final BlockAndTintGetter level;
    private final BlockPos pos;
    private final BlockState cover;

    CoverView(BlockAndTintGetter level, BlockPos pos, BlockState cover) {
        this.level = level;
        this.pos = pos.immutable();
        this.cover = cover;
    }

    @Override
    public BlockState getBlockState(BlockPos at) {
        if (at.equals(pos)) {
            return cover;
        }
        BlockState state = level.getBlockState(at);
        BlockState shown = CoverableBlock.connectsAs(level, at, state);
        return shown != null ? shown : state;
    }

    /** The frame's own block entity isn't the cover's; neighbours' are as they are. */
    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos at) {
        return at.equals(pos) ? null : level.getBlockEntity(at);
    }

    @Override
    public FluidState getFluidState(BlockPos at) {
        return level.getFluidState(at);
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos at, ColorResolver resolver) {
        return level.getBlockTint(at, resolver);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
