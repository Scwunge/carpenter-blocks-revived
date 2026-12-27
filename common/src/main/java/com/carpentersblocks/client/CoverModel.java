package com.carpentersblocks.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.block.coverable.CoverData;
import com.carpentersblocks.block.coverable.CoverableBlock;
import com.carpentersblocks.block.coverable.CoverableBlockEntity;
import com.carpentersblocks.block.slope.RailSlopes;
import com.carpentersblocks.block.slope.Slope;
import com.carpentersblocks.client.frame.FrameBuilder;
import com.carpentersblocks.client.frame.FrameMesh;
import com.carpentersblocks.client.frame.FrameModels;
import com.carpentersblocks.client.frame.LayeredQuad;
import com.carpentersblocks.client.frame.Quads;
import com.carpentersblocks.client.frame.RailSlopeFill;

/**
 * The model of a coverable block in the world, shared by both loaders' wrappers: the frame (from JSON, or built in
 * code) re-textured with the covers of the block entity, plus the rail slope fill above rails.
 * <p>
 * One is made for each baked frame model, so a resource reload (which bakes new models and may move sprites) starts
 * from empty mesh caches.
 */
public final class CoverModel {

    private final BlockStateModel frame;
    private final FrameModels.Cache frames = new FrameModels.Cache();
    private final RailSlopeFill railFill = new RailSlopeFill();

    public CoverModel(BlockStateModel frame) {
        this.frame = frame;
    }

    public BlockStateModel frame() {
        return frame;
    }

    /** The block's quads, grouped by cull face. */
    public Mesh part(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        FrameBuilder builder = FrameModels.builder(state.getBlock());
        CoverData data = coverData(level, pos, state, builder);
        FrameMesh mesh = builder == null ? null : frames.mesh(builder, state, builder.renderKey(level, pos, state));

        List<LayeredQuad> unculled = new ArrayList<>(quads(mesh, null, data, random));
        Slope fill = RailSlopes.slopeAbove(level, pos, state);
        if (fill != null) {
            unculled.addAll(CoverQuads.buildFill(railFill.mesh(fill).quads(null), data, random));
        }
        Map<Direction, List<LayeredQuad>> culled = new EnumMap<>(Direction.class);
        Set<Direction> hidden = data == null ? Set.of() : CoverCulling.hiddenFaces(level, pos, state);
        for (Direction cullFace : Direction.values()) {
            if (hidden.contains(cullFace)) {
                continue;
            }
            List<LayeredQuad> quads = quads(mesh, cullFace, data, random);
            if (!quads.isEmpty()) {
                culled.put(cullFace, quads);
            }
        }
        return new Mesh(culled, unculled);
    }

    /** The particles of the block: its cover's, or the frame's. */
    public TextureAtlasSprite particleIcon(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        BlockState source = particleSource(level, pos);
        return source != null ? Quads.model(source).particleIcon() : frame.particleIcon();
    }

    /**
     * The block whose particles a coverable block shows at {@code pos}. Digging and breaking particles sit on the
     * block and use the base cover; running and landing particles sit just above it and use the top face, as in the
     * original. {@code null} for the frame's own.
     */
    @Nullable
    public static BlockState particleSource(BlockGetter level, BlockPos pos) {
        BlockState source = null;
        if (level.getBlockState(pos).getBlock() instanceof CoverableBlock) {
            source = CoverableBlock.featureSensitiveState(level, pos, null);
        } else if (level.getBlockState(pos.below()).getBlock() instanceof CoverableBlock) {
            source = CoverableBlock.featureSensitiveState(level, pos.below(), Direction.UP);
        }
        return source != null && !(source.getBlock() instanceof CoverableBlock) ? source : null;
    }

    private List<LayeredQuad> quads(@Nullable FrameMesh mesh, @Nullable Direction cullFace, @Nullable CoverData data,
            RandomSource random) {
        return mesh == null ? CoverQuads.build(frame, cullFace, data, random)
                : CoverQuads.build(mesh.quads(cullFace), cullFace, data, random);
    }

    @Nullable
    private static CoverData coverData(BlockAndTintGetter level, BlockPos pos, BlockState state,
            @Nullable FrameBuilder builder) {
        BlockPos coverPos = builder == null ? pos : builder.coverSource(level, pos, state);
        return level.getBlockEntity(coverPos) instanceof CoverableBlockEntity blockEntity
                ? blockEntity.getCoverData()
                : null;
    }

    /** The quads of one block, by cull face. */
    public record Mesh(Map<Direction, List<LayeredQuad>> culled, List<LayeredQuad> unculled) {

        public List<LayeredQuad> quads(@Nullable Direction direction) {
            return direction == null ? unculled : culled.getOrDefault(direction, List.of());
        }

        /**
         * The quads split by the chunk layer each draws in, lowest layer first, for a model that hands the game one
         * part per layer. Each part draws with ambient occlusion, as vanilla blocks do.
         */
        public List<Layer> byLayer() {
            Map<ChunkSectionLayer, Layer> layers = new EnumMap<>(ChunkSectionLayer.class);
            for (LayeredQuad quad : unculled) {
                layers.computeIfAbsent(quad.layer(), Layer::new).unculled.add(quad.quad());
            }
            for (Map.Entry<Direction, List<LayeredQuad>> entry : culled.entrySet()) {
                for (LayeredQuad quad : entry.getValue()) {
                    layers.computeIfAbsent(quad.layer(), Layer::new).culled
                            .computeIfAbsent(entry.getKey(), d -> new ArrayList<>()).add(quad.quad());
                }
            }
            return List.copyOf(layers.values());
        }
    }

    /** The quads of one block that draw in one chunk layer. */
    public static final class Layer {
        private final ChunkSectionLayer layer;
        private final Map<Direction, List<BakedQuad>> culled = new EnumMap<>(Direction.class);
        private final List<BakedQuad> unculled = new ArrayList<>();

        private Layer(ChunkSectionLayer layer) {
            this.layer = layer;
        }

        public ChunkSectionLayer layer() {
            return layer;
        }

        public List<BakedQuad> quads(@Nullable Direction direction) {
            return direction == null ? unculled : culled.getOrDefault(direction, List.of());
        }
    }
}
