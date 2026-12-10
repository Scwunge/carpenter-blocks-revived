package com.carpentersblocks.neoforge.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.client.CoverModel;

/**
 * NeoForge model that draws the frame re-textured with its covers. A block draws in one chunk layer unless its model
 * parts say otherwise, so the quads go out as one part per layer.
 */
public class NeoForgeCoverModel extends DelegateBlockStateModel {

    private final CoverModel cover;

    public NeoForgeCoverModel(BlockStateModel frame) {
        super(frame);
        this.cover = new CoverModel(frame);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
            List<BlockModelPart> parts) {
        for (CoverModel.Layer layer : cover.part(level, pos, state, random).byLayer()) {
            parts.add(new LayerPart(layer, delegate.particleIcon()));
        }
    }

    @Override
    public TextureAtlasSprite particleIcon(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return cover.particleIcon(level, pos, state);
    }

    /** The quads of one block that draw in one layer, drawn with ambient occlusion as vanilla blocks are. */
    private record LayerPart(CoverModel.Layer layer, TextureAtlasSprite particle) implements BlockModelPart {

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return layer.quads(direction);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return true;
        }

        @Override
        public TextureAtlasSprite particleIcon() {
            return particle;
        }

        @Override
        public ChunkSectionLayer getRenderType(BlockState state) {
            return layer.layer();
        }
    }
}
