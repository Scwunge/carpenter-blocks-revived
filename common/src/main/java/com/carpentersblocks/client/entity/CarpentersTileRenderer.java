package com.carpentersblocks.client.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.block.barrier.Box;
import com.carpentersblocks.block.design.DesignList;
import com.carpentersblocks.client.frame.FixedQuads;
import com.carpentersblocks.entity.CarpentersTileEntity;
import com.carpentersblocks.entity.TileGeometry;

/**
 * Draws a Carpenter's Tile as a block-textured slab: the design (or the blank tile) on every face, in the dye color,
 * turned by the tile's rotation. Port of {@code RenderCarpentersTile}.
 */
public class CarpentersTileRenderer extends EntityRenderer<CarpentersTileEntity, CarpentersTileRenderer.State> {

    public static final Identifier BLANK = CarpentersBlocks.id("block/tile/blank");

    /** What a tile looks like this frame. */
    public static class State extends EntityRenderState {
        /** The tile's slab in its cell, in pixels. */
        public Box box = new Box(0, 0, 0, 16, 1, 16);
        public Identifier texture = BLANK;
        public int rotation;
        public int color = -1;
        /** From the entity's position to its cell's corner. */
        public float offsetX, offsetY, offsetZ;
    }

    public CarpentersTileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CarpentersTileEntity tile, State state, float partialTicks) {
        super.extractRenderState(tile, state, partialTicks);
        BlockPos pos = tile.getPos();
        AABB bounds = TileGeometry.box(pos, tile.getDirection()).move(-pos.getX(), -pos.getY(), -pos.getZ());
        state.box = new Box(bounds.minX * 16, bounds.minY * 16, bounds.minZ * 16, bounds.maxX * 16, bounds.maxY * 16,
                bounds.maxZ * 16);
        String design = tile.getDesign();
        state.texture = design.isEmpty() ? BLANK : DesignList.TILE.texture(design);
        state.rotation = tile.getRotation();
        state.color = 0xFF000000 | tile.getDye().getFireworkColor();
        state.offsetX = (float) (pos.getX() - tile.getX());
        state.offsetY = (float) (pos.getY() - tile.getY());
        state.offsetZ = (float) (pos.getZ() - tile.getZ());
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        TextureAtlasSprite sprite = FixedQuads.sprite(state.texture);
        poseStack.pushPose();
        poseStack.translate(state.offsetX, state.offsetY, state.offsetZ);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS),
                (pose, buffer) -> {
                    for (Direction face : Direction.values()) {
                        put(buffer, pose, FixedQuads.face(state.box, face, sprite, FixedQuads.NO_TINT,
                                state.rotation), state.color, state.lightCoords);
                    }
                });
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static void put(VertexConsumer buffer, PoseStack.Pose pose, BakedQuad quad, int color, int light) {
        Matrix4f matrix = pose.pose();
        Vector3f normal = pose.transformNormal(quad.direction().getUnitVec3f(), new Vector3f());
        for (int vertex = 0; vertex < 4; ++vertex) {
            Vector3f p = matrix.transformPosition(new Vector3f(quad.position(vertex)));
            long uv = quad.packedUV(vertex);
            buffer.addVertex(p.x(), p.y(), p.z(), color, UVPair.unpackU(uv), UVPair.unpackV(uv),
                    OverlayTexture.NO_OVERLAY, light, normal.x(), normal.y(), normal.z());
        }
    }
}
