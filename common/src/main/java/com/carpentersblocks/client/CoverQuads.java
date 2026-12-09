package com.carpentersblocks.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.carpentersblocks.block.barrier.Box;
import com.carpentersblocks.block.coverable.ChiselDesigns;
import com.carpentersblocks.block.coverable.CoverData;
import com.carpentersblocks.block.coverable.Overlay;
import com.carpentersblocks.block.slope.SlopedCoverFace;
import com.carpentersblocks.client.frame.FixedQuads;
import com.carpentersblocks.client.frame.FrameMesh;
import com.carpentersblocks.client.frame.Quads;

/**
 * Builds the quads of a coverable block, shared by both loaders' models.
 * <p>
 * The frame model supplies the geometry. Each frame quad is re-textured with the sprites the cover block shows on
 * that face, so grass sides, logs and the like keep their per-face textures and tinting. On top of that come the
 * overlay (grass, snow, ...) and the chisel design of the face's slot, as in the original's
 * {@code renderMultiTexturedSide}. Each quad carries the chunk layer it draws in: the cover quad's own, or those
 * below for the frame and what goes over it.
 */
public final class CoverQuads {

    /** Layer of the bare frame, whose texture has transparent gaps. */
    public static final ChunkSectionLayer FRAME_LAYER = ChunkSectionLayer.CUTOUT;
    /** Overlays have transparent fringes. */
    public static final ChunkSectionLayer OVERLAY_LAYER = ChunkSectionLayer.CUTOUT;
    /** Chisel designs are drawn see-through over the cover, as on the original's alpha pass. */
    public static final ChunkSectionLayer DESIGN_LAYER = ChunkSectionLayer.TRANSLUCENT;

    /** Covers that show their top on upward slopes; see {@link SlopedCoverFace}. */
    public static final TagKey<Block> SLOPE_TOP_COVERS = SlopedCoverFace.SLOPE_TOP_COVERS;

    private static final long SEED = 42L;

    private CoverQuads() {}

    /** Quads for one cull face ({@code null} for unculled quads) of a frame model from JSON. */
    public static List<BakedQuad> build(BlockStateModel frame, @Nullable Direction cullFace, @Nullable CoverData data,
            RandomSource random) {
        random.setSeed(SEED);
        List<BlockStateModelPart> parts = new ArrayList<>();
        frame.collectParts(random, parts);
        List<FrameMesh.Quad> frameQuads = new ArrayList<>();
        for (BakedQuad quad : Quads.quads(parts, cullFace)) {
            frameQuads.add(new FrameMesh.Quad(quad, null));
        }
        return build(frameQuads, cullFace, data, random);
    }

    /** Quads for one cull face of a code-built frame (see {@link FrameMesh}). */
    public static List<BakedQuad> build(List<FrameMesh.Quad> frameQuads, @Nullable Direction cullFace,
            @Nullable CoverData data, RandomSource random) {
        return build(frameQuads, cullFace, data, random, true);
    }

    /** Quads of the rail slope fill: the base cover only, without side covers, as the original drew it. */
    public static List<BakedQuad> buildFill(List<FrameMesh.Quad> frameQuads, @Nullable CoverData data,
            RandomSource random) {
        return build(frameQuads, null, data, random, false);
    }

    private static List<BakedQuad> build(List<FrameMesh.Quad> frameQuads, @Nullable Direction cullFace,
            @Nullable CoverData data, RandomSource random, boolean sideCovers) {
        List<BakedQuad> quads = new ArrayList<>(frameQuads.size() * 2);
        if (data == null || data.isEmpty()) {
            for (FrameMesh.Quad frameQuad : frameQuads) {
                quads.add(frameQuad.quad());
            }
            return quads;
        }

        for (FrameMesh.Quad meshQuad : frameQuads) {
            if (meshQuad.fixed()) {
                quads.add(meshQuad.quad());
                continue;
            }
            BakedQuad frameQuad = meshQuad.quad();
            addSlot(quads, frameQuad, meshQuad.sloped(), data, CoverData.BASE, random);

            int side = frameQuad.direction().get3DDataValue();
            if (sideCovers && meshQuad.sloped() == null && data.hasCover(side)) {
                addSideCover(quads, frameQuad, cullFace, data, side, random);
            }
        }
        return quads;
    }

    /** One frame quad drawn with the cover, overlay and chisel design of a slot, as the original's {@code renderSide}. */
    private static void addSlot(List<BakedQuad> quads, BakedQuad frameQuad, @Nullable FrameMesh.Sloped sloped,
            CoverData data, int slot, RandomSource random) {
        Direction face = frameQuad.direction();
        BlockState cover = data.cover(slot);
        boolean dyed = data.dye(slot) != null;

        // Cover (or bare frame)
        if (cover == null) {
            quads.add(dyed ? Quads.withTint(frameQuad, CoverTint.dye(slot)) : frameQuad);
        } else {
            Direction spriteFace = sloped == null ? face : slopedFace(cover, sloped);
            addCover(quads, frameQuad, spriteFace, cover, slot, dyed, random);
        }

        // Overlay
        Overlay overlay = data.overlay(slot);
        Identifier overlayTexture = overlay == null ? null : overlay.texture(face);
        if (overlayTexture != null) {
            quads.add(Quads.retexture(frameQuad, Quads.sprite(overlayTexture), OVERLAY_LAYER,
                    overlay.tinted() ? CoverTint.overlay(slot) : -1));
        }

        // Chisel design
        String design = data.design(slot);
        if (design != null && cover != null) {
            quads.add(Quads.retexture(frameQuad, Quads.sprite(ChiselDesigns.texture(design)), DESIGN_LAYER, -1));
        }
    }

    /** How far a side cover stands out from its face, as the original's {@code getSideCoverRenderBounds}. */
    private static final float SIDE_COVER_DEPTH = 1.0F / 16.0F;
    /** Snow on top stands as deep as a vanilla snow layer. */
    private static final float SNOW_SIDE_COVER_DEPTH = 2.0F / 16.0F;

    /**
     * A side cover: a plate standing out from {@code frameQuad} by a pixel, drawn with the side's slot, as the
     * original's {@code renderSideBlocks}. The face under it keeps the base cover, so see-through side covers show
     * the base behind them. A plate on the block's edge reaches into the neighbor's space and is culled with the
     * face; its UVs come from that space, as the original drew it there.
     */
    private static void addSideCover(List<BakedQuad> quads, BakedQuad frameQuad, @Nullable Direction cullFace,
            CoverData data, int slot, RandomSource random) {
        Direction side = frameQuad.direction();
        BlockState cover = data.cover(slot);
        float depth = side == Direction.UP && (cover.is(Blocks.SNOW_BLOCK) || cover.is(Blocks.SNOW))
                ? SNOW_SIDE_COVER_DEPTH : SIDE_COVER_DEPTH;

        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        for (Vector3fc position : Quads.positions(frameQuad)) {
            for (int axis = 0; axis < 3; ++axis) {
                float p = position.get(axis);
                min[axis] = Math.min(min[axis], p);
                max[axis] = Math.max(max[axis], p);
            }
        }
        int axis = side.getAxis().ordinal();
        if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            max[axis] = min[axis] + depth;
        } else {
            min[axis] = max[axis] - depth;
        }
        Box plate = new Box(min[0] * 16, min[1] * 16, min[2] * 16, max[0] * 16, max[1] * 16, max[2] * 16);

        // The back lies against the face, hidden unless a see-through base cover shows it from the far side
        BlockState base = data.cover(CoverData.BASE);
        boolean showBack = base != null && faceQuads(base, side, random).stream()
                .anyMatch(quad -> quad.materialInfo().layer() != ChunkSectionLayer.SOLID);

        Vector3f uvShift = cullFace == null ? new Vector3f()
                : new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
        for (Direction face : Direction.values()) {
            if (face == side.getOpposite() && !showBack) {
                continue;
            }
            Vector3f[] corners = FixedQuads.faceCorners(plate, face);
            float[][] uv = new float[4][];
            for (int i = 0; i < 4; ++i) {
                uv[i] = FrameMesh.project(new Vector3f(corners[i]).sub(uvShift), face);
            }
            BakedQuad quad = Quads.bake(corners, uv, face, frameQuad.materialInfo());
            addSlot(quads, quad, null, data, slot, random);
        }
    }

    /**
     * The cover face whose sprite a sloped quad shows, as the original's {@code getUniqueIcon}: the side texture by
     * default; pillar ends when the pillar stands upright (bark when it lies down); the top for directional blocks
     * on anything but plain wedges; and the top of grass-like blocks on upward slopes.
     */
    public static Direction slopedFace(BlockState cover, FrameMesh.Sloped sloped) {
        return SlopedCoverFace.of(cover, sloped.positive(), sloped.side(), sloped.wedge());
    }

    private static void addCover(List<BakedQuad> quads, BakedQuad frameQuad, Direction face, BlockState cover,
            int slot, boolean dyed, RandomSource random) {
        // Panes and bars have no full faces; show their main texture, as the original did
        List<BakedQuad> coverQuads = cover.getBlock() instanceof IronBarsBlock ? List.of()
                : faceQuads(cover, face, random);

        if (coverQuads.isEmpty()) {
            BlockStateModel coverModel = Quads.model(cover);
            ChunkSectionLayer layer = coverModel.hasMaterialFlag(BakedQuad.FLAG_TRANSLUCENT)
                    ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.CUTOUT;
            quads.add(Quads.retexture(frameQuad, coverModel.particleMaterial().sprite(), layer,
                    dyed ? CoverTint.dye(slot) : -1));
            return;
        }
        List<float[]> drawn = new ArrayList<>();
        for (BakedQuad coverQuad : coverQuads) {
            int start = quads.size();
            BakedQuad.MaterialInfo material = coverQuad.materialInfo();
            int tint = dyed ? CoverTint.dye(slot)
                    : material.isTinted() ? CoverTint.cover(slot, material.tintIndex()) : -1;
            float[] bounds = faceBounds(coverQuad, face);
            if (bounds[0] <= EPSILON && bounds[1] <= EPSILON && bounds[2] >= 1 - EPSILON && bounds[3] >= 1 - EPSILON) {
                // Only the part of the sprite the quad shows: CTM sprites are sheets of tiles, one per quad
                quads.add(Quads.retexture(frameQuad, material.sprite(), material.layer(), tint,
                        Quads.spriteRegion(coverQuad)));
            } else {
                addPartial(quads, frameQuad, coverQuad, face, bounds, tint);
            }
            // A glowing cover quad keeps its light emission, which retexturing the frame's quad would drop
            if (material.lightEmission() > frameQuad.materialInfo().lightEmission()) {
                for (int i = start; i < quads.size(); ++i) {
                    quads.set(i, Quads.withEmission(quads.get(i), material.lightEmission()));
                }
            }
            lift(quads, start, face, overlaps(drawn, bounds));
            drawn.add(bounds);
        }
    }

    /** How far each overlapping quad of a cover stands off the one beneath it, in blocks: too little to see. */
    private static final float LAYER_LIFT = 1.0E-3F;

    /** How many of the cover quads already drawn on this face lie under {@code bounds}. */
    private static int overlaps(List<float[]> drawn, float[] bounds) {
        int count = 0;
        for (float[] other : drawn) {
            if (Math.min(bounds[2], other[2]) - Math.max(bounds[0], other[0]) > EPSILON
                    && Math.min(bounds[3], other[3]) - Math.max(bounds[1], other[1]) > EPSILON) {
                ++count;
            }
        }
        return count;
    }

    /**
     * Moves the quads made from an overlay quad (a circuit over its base, say) off the quads beneath it. The overlay
     * is often cut into smaller pieces than its base, so the two don't land on exactly the same depths and flicker
     * through each other.
     */
    private static void lift(List<BakedQuad> quads, int start, Direction face, int level) {
        if (level == 0) {
            return;
        }
        float distance = LAYER_LIFT * level;
        Vector3f offset = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ()).mul(distance);
        for (int i = start; i < quads.size(); ++i) {
            quads.set(i, Quads.moved(quads.get(i), offset));
        }
    }

    private static final float EPSILON = 1.0E-4F;

    /** Where a cover quad lies on its face, as {@code {minU, minV, maxU, maxV}} of {@link FrameMesh#project}. */
    private static float[] faceBounds(BakedQuad quad, Direction face) {
        float[] bounds = { Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        for (float[] p : faceCoords(quad, face)) {
            bounds[0] = Math.min(bounds[0], p[0]);
            bounds[1] = Math.min(bounds[1], p[1]);
            bounds[2] = Math.max(bounds[2], p[0]);
            bounds[3] = Math.max(bounds[3], p[1]);
        }
        return bounds;
    }

    private static float[][] faceCoords(BakedQuad quad, Direction face) {
        float[][] coords = new float[4][];
        for (int vertex = 0; vertex < 4; ++vertex) {
            coords[vertex] = FrameMesh.project(new Vector3f(quad.position(vertex)), face);
        }
        return coords;
    }

    /**
     * A cover quad that fills only part of its face (connected-texture models split faces into quarters, for one):
     * the frame quad is clipped to that part and takes the cover quad's own UVs there, instead of stretching each
     * piece over the whole face.
     */
    private static void addPartial(List<BakedQuad> quads, BakedQuad frameQuad, BakedQuad coverQuad, Direction face,
            float[] bounds, int tint) {
        // Where on the face each frame vertex is, read from its UVs as retexturing does
        float[][] frameCoords = Quads.uvs(frameQuad);
        float[][] framePositions = new float[4][];
        for (int vertex = 0; vertex < 4; ++vertex) {
            Vector3fc p = frameQuad.position(vertex);
            framePositions[vertex] = new float[] { p.x(), p.y(), p.z() };
        }
        Affine toPosition = Affine.fit(frameCoords, framePositions);
        Affine toUv = Affine.fit(faceCoords(coverQuad, face), Quads.uvs(coverQuad));
        if (toPosition == null || toUv == null) {
            return;
        }

        List<float[]> polygon = clip(List.of(frameCoords), bounds);
        if (polygon.size() < 3) {
            return;
        }
        BakedQuad.MaterialInfo cover = coverQuad.materialInfo();
        BakedQuad.MaterialInfo material = Quads.material(cover.sprite(), cover.layer(), tint,
                frameQuad.materialInfo().shade(), frameQuad.materialInfo().lightEmission());
        // Fan the clipped polygon into quads; a triangle repeats its last corner
        for (int start = 1; start < polygon.size() - 1; start += 2) {
            Vector3f[] positions = new Vector3f[4];
            float[][] uvs = new float[4][];
            for (int vertex = 0; vertex < 4; ++vertex) {
                float[] p = polygon.get(vertex == 0 ? 0 : Math.min(start + vertex - 1, polygon.size() - 1));
                float[] position = toPosition.apply(p);
                positions[vertex] = new Vector3f(position[0], position[1], position[2]);
                uvs[vertex] = toUv.apply(p);
            }
            quads.add(Quads.bake(positions, uvs, frameQuad.direction(), material));
        }
    }

    /** Clips a polygon to the rectangle {@code {minU, minV, maxU, maxV}}, dropping repeated corners. */
    private static List<float[]> clip(List<float[]> polygon, float[] bounds) {
        for (int edge = 0; edge < 4; ++edge) {
            int axis = edge & 1;
            boolean upper = edge >= 2;
            float limit = bounds[edge];
            List<float[]> out = new ArrayList<>();
            for (int i = 0; i < polygon.size(); ++i) {
                float[] a = polygon.get(i);
                float[] b = polygon.get((i + 1) % polygon.size());
                boolean aIn = upper ? a[axis] <= limit : a[axis] >= limit;
                boolean bIn = upper ? b[axis] <= limit : b[axis] >= limit;
                if (aIn) {
                    out.add(a);
                }
                if (aIn != bIn) {
                    float t = (limit - a[axis]) / (b[axis] - a[axis]);
                    out.add(new float[] { a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t });
                }
            }
            polygon = out;
        }
        List<float[]> distinct = new ArrayList<>();
        for (float[] p : polygon) {
            float[] last = distinct.isEmpty() ? null : distinct.get(distinct.size() - 1);
            if (last == null || Math.abs(last[0] - p[0]) > EPSILON || Math.abs(last[1] - p[1]) > EPSILON) {
                distinct.add(p);
            }
        }
        if (distinct.size() > 1) {
            float[] first = distinct.get(0), last = distinct.get(distinct.size() - 1);
            if (Math.abs(last[0] - first[0]) <= EPSILON && Math.abs(last[1] - first[1]) <= EPSILON) {
                distinct.remove(distinct.size() - 1);
            }
        }
        return distinct;
    }

    /** An affine map from a point on a face to values (a position, a UV), fitted to a quad's corners. */
    private record Affine(float[] origin, float[] alongU, float[] alongV, float[] p0, float[] e1, float[] e2,
            float det) {

        /** Fits the map through the three corners that span the most area, or {@code null} for a degenerate quad. */
        @Nullable
        static Affine fit(float[][] points, float[][] values) {
            int[][] triples = { { 0, 1, 2 }, { 0, 1, 3 }, { 0, 2, 3 }, { 1, 2, 3 } };
            Affine best = null;
            for (int[] t : triples) {
                float[] p0 = points[t[0]];
                float[] e1 = { points[t[1]][0] - p0[0], points[t[1]][1] - p0[1] };
                float[] e2 = { points[t[2]][0] - p0[0], points[t[2]][1] - p0[1] };
                float det = e1[0] * e2[1] - e1[1] * e2[0];
                if (Math.abs(det) > 1.0E-8F && (best == null || Math.abs(det) > Math.abs(best.det))) {
                    int n = values[0].length;
                    float[] origin = new float[n], alongU = new float[n], alongV = new float[n];
                    for (int k = 0; k < n; ++k) {
                        origin[k] = values[t[0]][k];
                        alongU[k] = values[t[1]][k] - origin[k];
                        alongV[k] = values[t[2]][k] - origin[k];
                    }
                    best = new Affine(origin, alongU, alongV, p0, e1, e2, det);
                }
            }
            return best;
        }

        float[] apply(float[] p) {
            float dx = p[0] - p0[0], dy = p[1] - p0[1];
            float s = (dx * e2[1] - dy * e2[0]) / det;
            float t = (e1[0] * dy - e1[1] * dx) / det;
            float[] out = new float[origin.length];
            for (int k = 0; k < out.length; ++k) {
                out[k] = origin[k] + alongU[k] * s + alongV[k] * t;
            }
            return out;
        }
    }

    /** The cover model's quads facing {@code face}, whether or not the model marks them as culled. */
    private static List<BakedQuad> faceQuads(BlockState state, Direction face, RandomSource random) {
        List<BlockStateModelPart> parts = Quads.parts(state, random, SEED);
        List<BakedQuad> culled = Quads.quads(parts, face);
        if (!culled.isEmpty()) {
            return culled;
        }

        List<BakedQuad> facing = new ArrayList<>();
        for (BakedQuad quad : Quads.quads(parts, null)) {
            if (quad.direction() == face) {
                facing.add(quad);
            }
        }
        return facing;
    }
}
