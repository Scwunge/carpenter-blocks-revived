package com.carpentersblocks.fabric.client;

import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.client.CoverModel;

/** Fabric Renderer API model that draws the frame re-textured with its covers. */
public class FabricCoverModel extends WrapperBlockStateModel {

    private static final Direction[] CULL_FACES = { null, Direction.DOWN, Direction.UP, Direction.NORTH,
            Direction.SOUTH, Direction.WEST, Direction.EAST };

    private final CoverModel cover;

    public FabricCoverModel(BlockStateModel frame) {
        super(frame);
        this.cover = new CoverModel(frame);
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state,
            RandomSource random, Predicate<@Nullable Direction> cullTest) {
        CoverModel.Part part = cover.part(level, pos, state, random);
        for (Direction cullFace : CULL_FACES) {
            if (cullFace != null && cullTest.test(cullFace)) {
                continue;
            }
            for (BakedQuad quad : part.getQuads(cullFace)) {
                emitter.fromBakedQuad(quad);
                emitter.cullFace(cullFace);
                emitter.emit();
            }
        }
    }

    /** Every block draws its own covers, so no two share geometry. */
    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state,
            RandomSource random) {
        return null;
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return cover.particleMaterial(level, pos, state);
    }

    @Override
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return cover.part(level, pos, state, random).materialFlags();
    }
}
