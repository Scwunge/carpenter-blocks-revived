package com.carpentersblocks.client.frame;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Building and reading baked quads, which are immutable records: four positions, four packed UVs, a face, a sprite,
 * tint index, shading and light emission. The chunk layer a quad draws in travels beside it, in a {@link LayeredQuad}.
 */
public final class Quads {

    /** Light emission of glowing quads, drawn at full brightness. */
    public static final int FULL_EMISSION = 15;

    /**
     * The chunk layer a model part draws in, given the block state it was collected for. Vanilla draws every part of
     * a block in the block's layer; NeoForge lets a part choose its own, which its loader sets here.
     */
    public static volatile BiFunction<BlockModelPart, BlockState, ChunkSectionLayer> partLayer =
            (part, state) -> ItemBlockRenderTypes.getChunkRenderType(state);

    private Quads() {}

    /** A model part and the layer it draws in. */
    public record Part(BlockModelPart part, ChunkSectionLayer layer) {}

    public static TextureAtlasSprite sprite(Identifier texture) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(texture);
    }

    public static BlockStateModel model(BlockState state) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
    }

    public static QuadMaterial material(TextureAtlasSprite sprite, ChunkSectionLayer layer, int tintIndex,
            boolean shade, int lightEmission) {
        return new QuadMaterial(sprite, layer, tintIndex, shade, lightEmission);
    }

    /** A shaded, untinted material in the cutout layer, which frames and their fixed parts use. */
    public static QuadMaterial material(TextureAtlasSprite sprite) {
        return material(sprite, ChunkSectionLayer.CUTOUT, -1, true, 0);
    }

    /** A quad from four corners (block units) and their UVs (0 to 1 across the material's sprite). */
    public static LayeredQuad bake(Vector3fc[] corners, float[][] uv, Direction face, QuadMaterial material) {
        TextureAtlasSprite sprite = material.sprite();
        long[] packed = new long[4];
        for (int i = 0; i < 4; ++i) {
            packed[i] = UVPair.pack(sprite.getU0() + (sprite.getU1() - sprite.getU0()) * uv[i][0],
                    sprite.getV0() + (sprite.getV1() - sprite.getV0()) * uv[i][1]);
        }
        return new LayeredQuad(new BakedQuad(new Vector3f(corners[0]), new Vector3f(corners[1]),
                new Vector3f(corners[2]), new Vector3f(corners[3]), packed[0], packed[1], packed[2], packed[3],
                material.tintIndex(), face, sprite, material.shade(), material.lightEmission()), material.layer());
    }

    /** A quad from four corners and their UVs, with the face nearest to the corners' normal. */
    public static LayeredQuad bake(Vector3fc[] corners, float[][] uv, QuadMaterial material) {
        Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[1]));
        return bake(corners, uv, Direction.getApproximateNearest(normal.x, normal.y, normal.z), material);
    }

    public static Vector3fc[] positions(LayeredQuad quad) {
        return new Vector3fc[] { quad.position0(), quad.position1(), quad.position2(), quad.position3() };
    }

    /** A vertex's UV across its sprite, 0 to 1. */
    public static float[] uv(LayeredQuad quad, int vertex) {
        TextureAtlasSprite sprite = quad.sprite();
        long packed = quad.packedUV(vertex);
        return new float[] { (UVPair.unpackU(packed) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()),
                (UVPair.unpackV(packed) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) };
    }

    public static float[][] uvs(LayeredQuad quad) {
        return new float[][] { uv(quad, 0), uv(quad, 1), uv(quad, 2), uv(quad, 3) };
    }

    /** {@code quad} with another material, its UVs moved onto the new material's sprite. */
    public static LayeredQuad withMaterial(LayeredQuad quad, QuadMaterial material) {
        return bake(positions(quad), uvs(quad), quad.direction(), material);
    }

    /** {@code quad} drawn with {@code sprite} in {@code layer}, shaded as before. */
    public static LayeredQuad retexture(LayeredQuad quad, TextureAtlasSprite sprite, ChunkSectionLayer layer,
            int tintIndex) {
        QuadMaterial from = quad.materialInfo();
        return withMaterial(quad, material(sprite, layer, tintIndex, from.shade(), from.lightEmission()));
    }

    /**
     * {@code quad} drawn with {@code region} of {@code sprite} (see {@link #spriteRegion}) where it had its whole
     * sprite, in {@code layer}, shaded as before.
     */
    public static LayeredQuad retexture(LayeredQuad quad, TextureAtlasSprite sprite, ChunkSectionLayer layer,
            int tintIndex, float[] region) {
        QuadMaterial from = quad.materialInfo();
        float[][] uv = uvs(quad);
        for (float[] vertex : uv) {
            vertex[0] = region[0] + (region[2] - region[0]) * vertex[0];
            vertex[1] = region[1] + (region[3] - region[1]) * vertex[1];
        }
        return bake(positions(quad), uv, quad.direction(),
                material(sprite, layer, tintIndex, from.shade(), from.lightEmission()));
    }

    /** Where on its sprite a quad's UVs lie, as {@code {minU, minV, maxU, maxV}} from 0 to 1. */
    public static float[] spriteRegion(LayeredQuad quad) {
        float[] region = { Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        for (float[] uv : uvs(quad)) {
            region[0] = Math.min(region[0], uv[0]);
            region[1] = Math.min(region[1], uv[1]);
            region[2] = Math.max(region[2], uv[0]);
            region[3] = Math.max(region[3], uv[1]);
        }
        return region;
    }

    /** {@code quad} lit at full brightness whatever its surroundings, unshaded. */
    public static LayeredQuad emissive(LayeredQuad quad) {
        QuadMaterial m = quad.materialInfo();
        return remade(quad, quad.position0(), quad.position1(), quad.position2(), quad.position3(), m.tintIndex(),
                false, FULL_EMISSION, m.layer());
    }

    /** {@code quad} with at least {@code emission} light emission, as glowing cover quads have. */
    public static LayeredQuad withEmission(LayeredQuad quad, int emission) {
        QuadMaterial m = quad.materialInfo();
        return remade(quad, quad.position0(), quad.position1(), quad.position2(), quad.position3(), m.tintIndex(),
                m.shade(), Math.max(m.lightEmission(), emission), m.layer());
    }

    /** {@code quad} moved by {@code offset} blocks. */
    public static LayeredQuad moved(LayeredQuad quad, Vector3fc offset) {
        QuadMaterial m = quad.materialInfo();
        return remade(quad, new Vector3f(quad.position0()).add(offset), new Vector3f(quad.position1()).add(offset),
                new Vector3f(quad.position2()).add(offset), new Vector3f(quad.position3()).add(offset),
                m.tintIndex(), m.shade(), m.lightEmission(), m.layer());
    }

    /** {@code quad} with another tint index, for quads a block color tints. */
    public static LayeredQuad withTint(LayeredQuad quad, int tintIndex) {
        QuadMaterial m = quad.materialInfo();
        return remade(quad, quad.position0(), quad.position1(), quad.position2(), quad.position3(), tintIndex,
                m.shade(), m.lightEmission(), m.layer());
    }

    /** {@code quad} in another chunk layer. */
    public static LayeredQuad withLayer(LayeredQuad quad, ChunkSectionLayer layer) {
        return quad.layer() == layer ? quad : new LayeredQuad(quad.quad(), layer);
    }

    private static LayeredQuad remade(LayeredQuad quad, Vector3fc p0, Vector3fc p1, Vector3fc p2, Vector3fc p3,
            int tintIndex, boolean shade, int lightEmission, ChunkSectionLayer layer) {
        BakedQuad q = quad.quad();
        return new LayeredQuad(new BakedQuad(p0, p1, p2, p3, q.packedUV0(), q.packedUV1(), q.packedUV2(),
                q.packedUV3(), tintIndex, q.direction(), q.sprite(), shade, lightEmission), layer);
    }

    /** {@code quad} as the layer of a model part draws it. */
    public static LayeredQuad layered(BakedQuad quad, ChunkSectionLayer layer) {
        return new LayeredQuad(quad, layer);
    }

    /** The parts a block state's model draws, the same every call. */
    public static List<Part> parts(BlockState state, RandomSource random, long seed) {
        random.setSeed(seed);
        List<BlockModelPart> parts = new ArrayList<>();
        model(state).collectParts(random, parts);
        List<Part> layered = new ArrayList<>(parts.size());
        BiFunction<BlockModelPart, BlockState, ChunkSectionLayer> layerOf = partLayer;
        for (BlockModelPart part : parts) {
            layered.add(new Part(part, layerOf.apply(part, state)));
        }
        return layered;
    }

    /** The parts of a frame model that is not a block's own, all drawn in {@code layer}. */
    public static List<Part> parts(BlockStateModel model, RandomSource random, long seed, ChunkSectionLayer layer) {
        random.setSeed(seed);
        List<BlockModelPart> parts = new ArrayList<>();
        model.collectParts(random, parts);
        List<Part> layered = new ArrayList<>(parts.size());
        for (BlockModelPart part : parts) {
            layered.add(new Part(part, layer));
        }
        return layered;
    }

    /** Every quad of a block state's model for one cull face ({@code null} for unculled ones). */
    public static List<LayeredQuad> quads(List<Part> parts, @Nullable Direction cullFace) {
        List<LayeredQuad> quads = new ArrayList<>();
        for (Part part : parts) {
            for (BakedQuad quad : part.part().getQuads(cullFace)) {
                quads.add(new LayeredQuad(quad, part.layer()));
            }
        }
        return quads;
    }
}
