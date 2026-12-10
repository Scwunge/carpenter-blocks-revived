package com.carpentersblocks.client.frame;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Building and reading baked quads, which are immutable records: four positions, four packed UVs, a face and a
 * material that holds the sprite, chunk layer, tint index, shading and light emission.
 */
public final class Quads {

    /** Light emission of glowing quads, drawn at full brightness. */
    public static final int FULL_EMISSION = 15;

    private Quads() {}

    public static TextureAtlasSprite sprite(Identifier texture) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(texture);
    }

    public static BlockStateModel model(BlockState state) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
    }

    public static BakedQuad.MaterialInfo material(TextureAtlasSprite sprite, ChunkSectionLayer layer, int tintIndex,
            boolean shade, int lightEmission) {
        return new BakedQuad.MaterialInfo(sprite, layer,
                layer.translucent() ? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet(), tintIndex,
                shade, lightEmission);
    }

    /** A shaded, untinted material in the cutout layer, which frames and their fixed parts use. */
    public static BakedQuad.MaterialInfo material(TextureAtlasSprite sprite) {
        return material(sprite, ChunkSectionLayer.CUTOUT, -1, true, 0);
    }

    /** A quad from four corners (block units) and their UVs (0 to 1 across the material's sprite). */
    public static BakedQuad bake(Vector3fc[] corners, float[][] uv, Direction face, BakedQuad.MaterialInfo material) {
        TextureAtlasSprite sprite = material.sprite();
        long[] packed = new long[4];
        for (int i = 0; i < 4; ++i) {
            packed[i] = UVPair.pack(sprite.getU0() + (sprite.getU1() - sprite.getU0()) * uv[i][0],
                    sprite.getV0() + (sprite.getV1() - sprite.getV0()) * uv[i][1]);
        }
        return new BakedQuad(new Vector3f(corners[0]), new Vector3f(corners[1]), new Vector3f(corners[2]),
                new Vector3f(corners[3]), packed[0], packed[1], packed[2], packed[3], face, material);
    }

    /** A quad from four corners and their UVs, with the face nearest to the corners' normal. */
    public static BakedQuad bake(Vector3fc[] corners, float[][] uv, BakedQuad.MaterialInfo material) {
        Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[1]));
        return bake(corners, uv, Direction.getApproximateNearest(normal.x, normal.y, normal.z), material);
    }

    public static Vector3fc[] positions(BakedQuad quad) {
        return new Vector3fc[] { quad.position0(), quad.position1(), quad.position2(), quad.position3() };
    }

    /** A vertex's UV across its sprite, 0 to 1. */
    public static float[] uv(BakedQuad quad, int vertex) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        long packed = quad.packedUV(vertex);
        return new float[] { (UVPair.unpackU(packed) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()),
                (UVPair.unpackV(packed) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) };
    }

    public static float[][] uvs(BakedQuad quad) {
        return new float[][] { uv(quad, 0), uv(quad, 1), uv(quad, 2), uv(quad, 3) };
    }

    /** {@code quad} with another material, its UVs moved onto the new material's sprite. */
    public static BakedQuad withMaterial(BakedQuad quad, BakedQuad.MaterialInfo material) {
        return bake(positions(quad), uvs(quad), quad.direction(), material);
    }

    /** {@code quad} drawn with {@code sprite} in {@code layer}, shaded as before. */
    public static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite sprite, ChunkSectionLayer layer,
            int tintIndex) {
        BakedQuad.MaterialInfo from = quad.materialInfo();
        return withMaterial(quad, material(sprite, layer, tintIndex, from.shade(), from.lightEmission()));
    }

    /**
     * {@code quad} drawn with {@code region} of {@code sprite} (see {@link #spriteRegion}) where it had its whole
     * sprite, in {@code layer}, shaded as before.
     */
    public static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite sprite, ChunkSectionLayer layer,
            int tintIndex, float[] region) {
        BakedQuad.MaterialInfo from = quad.materialInfo();
        float[][] uv = uvs(quad);
        for (float[] vertex : uv) {
            vertex[0] = region[0] + (region[2] - region[0]) * vertex[0];
            vertex[1] = region[1] + (region[3] - region[1]) * vertex[1];
        }
        return bake(positions(quad), uv, quad.direction(),
                material(sprite, layer, tintIndex, from.shade(), from.lightEmission()));
    }

    /** Where on its sprite a quad's UVs lie, as {@code {minU, minV, maxU, maxV}} from 0 to 1. */
    public static float[] spriteRegion(BakedQuad quad) {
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
    public static BakedQuad emissive(BakedQuad quad) {
        BakedQuad.MaterialInfo m = quad.materialInfo();
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(),
                new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.tintIndex(), false,
                        FULL_EMISSION));
    }

    /** {@code quad} with at least {@code emission} light emission, as glowing cover quads have. */
    public static BakedQuad withEmission(BakedQuad quad, int emission) {
        BakedQuad.MaterialInfo m = quad.materialInfo();
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(),
                new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), m.tintIndex(), m.shade(),
                        Math.max(m.lightEmission(), emission)));
    }

    /** {@code quad} moved by {@code offset} blocks. */
    public static BakedQuad moved(BakedQuad quad, Vector3fc offset) {
        return new BakedQuad(new Vector3f(quad.position0()).add(offset), new Vector3f(quad.position1()).add(offset),
                new Vector3f(quad.position2()).add(offset), new Vector3f(quad.position3()).add(offset),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(),
                quad.materialInfo());
    }

    /** {@code quad} with another tint index, for quads a block color tints. */
    public static BakedQuad withTint(BakedQuad quad, int tintIndex) {
        BakedQuad.MaterialInfo m = quad.materialInfo();
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(), quad.direction(),
                new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(), tintIndex, m.shade(),
                        m.lightEmission()));
    }

    /** {@code quad} in another chunk layer. */
    public static BakedQuad withLayer(BakedQuad quad, ChunkSectionLayer layer) {
        BakedQuad.MaterialInfo m = quad.materialInfo();
        return m.layer() == layer ? quad : withMaterial(quad, material(m.sprite(), layer, m.tintIndex(), m.shade(),
                m.lightEmission()));
    }

    /** The parts a block state's model draws, the same every call. */
    public static List<BlockStateModelPart> parts(BlockState state, RandomSource random, long seed) {
        random.setSeed(seed);
        List<BlockStateModelPart> parts = new ArrayList<>();
        model(state).collectParts(random, parts);
        return parts;
    }

    /** Every quad of a block state's model for one cull face ({@code null} for unculled ones). */
    public static List<BakedQuad> quads(List<BlockStateModelPart> parts, @Nullable Direction cullFace) {
        if (parts.size() == 1) {
            return parts.get(0).getQuads(cullFace);
        }
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            quads.addAll(part.getQuads(cullFace));
        }
        return quads;
    }
}
