package com.carpentersblocks.neoforge.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.block.coverable.CoverData;
import com.carpentersblocks.block.coverable.CoverableBlockEntity;
import com.carpentersblocks.block.slope.RailSlopes;
import com.carpentersblocks.block.slope.Slope;
import com.carpentersblocks.client.CoverCulling;
import com.carpentersblocks.client.CoverQuads;
import com.carpentersblocks.client.frame.FrameBuilder;
import com.carpentersblocks.client.frame.FrameMesh;
import com.carpentersblocks.client.frame.FrameModels;
import com.carpentersblocks.client.frame.RailSlopeFill;

/** NeoForge model that draws the frame re-textured with its covers. */
public class NeoForgeCoverModel extends BakedModelWrapper<BakedModel> {

    private static final ModelProperty<CoverData> COVERS = new ModelProperty<>();
    private static final ModelProperty<Object> FRAME_KEY = new ModelProperty<>();
    private static final ModelProperty<Slope> RAIL_FILL = new ModelProperty<>();
    /** Each cover's own model data, as that block would have it here (CTM's connections and random picks). */
    private static final ModelProperty<Map<BlockState, ModelData>> COVER_MODEL_DATA = new ModelProperty<>();
    /** Faces the cover hides against its neighbours; see {@link CoverCulling}. */
    private static final ModelProperty<Set<Direction>> HIDDEN_FACES = new ModelProperty<>();

    private final FrameModels.Cache frames = new FrameModels.Cache();
    private final RailSlopeFill railFill = new RailSlopeFill();

    public NeoForgeCoverModel(BakedModel frame) {
        super(frame);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        ModelData.Builder data = modelData.derive();
        FrameBuilder builder = FrameModels.builder(state.getBlock());
        BlockPos coverPos = builder == null ? pos : builder.coverSource(level, pos, state);
        if (level.getBlockEntity(coverPos) instanceof CoverableBlockEntity blockEntity) {
            CoverData covers = blockEntity.getCoverData();
            data.with(COVERS, covers);
            Map<BlockState, ModelData> coverData = new HashMap<>();
            for (int slot = 0; slot < CoverData.SLOTS; ++slot) {
                BlockState cover = covers.cover(slot);
                if (cover != null && !coverData.containsKey(cover)) {
                    coverData.put(cover, coverModelData(level, pos, cover));
                }
            }
            data.with(COVER_MODEL_DATA, coverData);
            data.with(HIDDEN_FACES, CoverCulling.hiddenFaces(level, pos, state));
        }
        if (builder != null) {
            data.with(FRAME_KEY, builder.renderKey(level, pos, state));
        }
        data.with(RAIL_FILL, RailSlopes.slopeAbove(level, pos, state));
        return data.build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
            ModelData data, @Nullable RenderType renderType) {
        if (state == null) {
            return super.getQuads(null, side, random, data, renderType);
        }
        Set<Direction> hidden = data.get(HIDDEN_FACES);
        if (side != null && hidden != null && hidden.contains(side)) {
            return List.of();
        }
        FrameBuilder builder = FrameModels.builder(state.getBlock());
        CoverQuads.CoverModels models = coverModels(data.get(COVER_MODEL_DATA));
        List<CoverQuads.Part> parts = builder == null
                ? CoverQuads.build(originalModel, state, side, data.get(COVERS), random, models)
                : CoverQuads.build(frames.mesh(builder, state, data.get(FRAME_KEY)).quads(side), side,
                        data.get(COVERS), random, models);
        Slope fill = data.get(RAIL_FILL);
        if (side == null && fill != null) {
            parts = new ArrayList<>(parts);
            parts.addAll(CoverQuads.buildFill(railFill.mesh(fill).quads(null), data.get(COVERS), random, models));
        }
        List<BakedQuad> quads = new ArrayList<>();
        for (CoverQuads.Part part : parts) {
            if (renderType == null || part.layer() == renderType) {
                BakedQuad quad = part.quad();
                // Glowing quads keep their baked full-bright light; ambient occlusion would darken them
                quads.add(part.emissive() ? new BakedQuad(quad.getVertices(), quad.getTintIndex(), quad.getDirection(),
                        quad.getSprite(), false, false) : quad);
            }
        }
        return quads;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        CoverData covers = data.get(COVERS);
        Set<RenderType> layers = new HashSet<>();
        // Fixed quads (blankets, handles, inlays, flames, potted plants) keep the frame's layer under any cover
        FrameBuilder builder = FrameModels.builder(state.getBlock());
        if (builder != null) {
            FrameMesh mesh = frames.mesh(builder, state, data.get(FRAME_KEY));
            if (mesh.hasFixed()) {
                layers.add(CoverQuads.FRAME_LAYER);
            }
            if (mesh.hasTranslucent()) {
                layers.add(CoverQuads.PANE_LAYER);
            }
        }
        if (covers == null) {
            layers.add(CoverQuads.FRAME_LAYER);
            return ChunkRenderTypeSet.of(layers);
        }
        // The base on every face, and each side cover on its plate
        for (int slot = 0; slot < CoverData.SLOTS; ++slot) {
            if (slot != CoverData.BASE && !covers.hasCover(slot)) {
                continue;
            }
            BlockState cover = covers.cover(slot);
            if (cover == null) {
                layers.add(CoverQuads.FRAME_LAYER);
            } else {
                layers.addAll(layersOf(cover));
            }
            if (covers.overlay(slot) != null) {
                layers.add(CoverQuads.OVERLAY_LAYER);
            }
            if (cover != null && covers.design(slot) != null) {
                layers.add(CoverQuads.DESIGN_LAYER);
            }
        }
        return ChunkRenderTypeSet.of(layers);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        CoverData covers = data.get(COVERS);
        BlockState base = covers == null ? null : covers.cover(CoverData.BASE);
        if (base != null) {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(base).getParticleIcon(ModelData.EMPTY);
        }
        return super.getParticleIcon(data);
    }

    /**
     * The model data the cover's own model asks for in the frame's place, or none if it can't work it out: a
     * machine's model may expect its own block entity there and fail on the frame's.
     * The model sees the world through {@link CoverView}, so connected textures join other covered blocks and
     * the real block.
     */
    private static ModelData coverModelData(BlockAndTintGetter level, BlockPos pos, BlockState cover) {
        try {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(cover)
                    .getModelData(new CoverView(level, pos, cover), pos, cover, ModelData.EMPTY);
        } catch (RuntimeException e) {
            return ModelData.EMPTY;
        }
    }

    /** Reads each cover's model with the model data it would have in the frame's place. */
    private static CoverQuads.CoverModels coverModels(@Nullable Map<BlockState, ModelData> coverData) {
        return new CoverQuads.CoverModels() {
            @Override
            public RenderType layer(BlockState cover) {
                return layerOf(cover);
            }

            @Override
            public List<BakedQuad> quads(BakedModel model, BlockState cover, @Nullable Direction side,
                    RandomSource random) {
                ModelData modelData = coverData == null ? ModelData.EMPTY
                        : coverData.getOrDefault(cover, ModelData.EMPTY);
                return quadsIn(model, cover, side, random, modelData, null);
            }

            @Override
            public List<RenderType> layers(BlockState cover) {
                return layersOf(cover);
            }

            @Override
            public List<BakedQuad> quads(BakedModel model, BlockState cover, @Nullable Direction side,
                    RandomSource random, RenderType layer) {
                ModelData modelData = coverData == null ? ModelData.EMPTY
                        : coverData.getOrDefault(cover, ModelData.EMPTY);
                return quadsIn(model, cover, side, random, modelData, layer);
            }
        };
    }

    private static List<BakedQuad> quadsIn(BakedModel model, BlockState cover, @Nullable Direction side,
            RandomSource random, ModelData modelData, @Nullable RenderType layer) {
        try {
            return model.getQuads(cover, side, random, modelData, layer);
        } catch (RuntimeException e) {
            // A model that needs its own block entity's data draws plain instead of breaking the chunk
            return model.getQuads(cover, side, random, ModelData.EMPTY, layer);
        }
    }

    /** Every chunk layer the cover's own model renders in, its main one first. */
    private static List<RenderType> layersOf(BlockState cover) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(cover);
        List<RenderType> layers = new ArrayList<>();
        for (RenderType type : model.getRenderTypes(cover, RandomSource.create(42L), ModelData.EMPTY)) {
            layers.add(type);
        }
        return layers.isEmpty() ? List.of(RenderType.solid()) : layers;
    }

    /** First chunk layer the cover's own model renders in. */
    private static RenderType layerOf(BlockState cover) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(cover);
        ChunkRenderTypeSet types = model.getRenderTypes(cover, RandomSource.create(42L), ModelData.EMPTY);
        for (RenderType type : types) {
            return type;
        }
        return RenderType.solid();
    }
}
