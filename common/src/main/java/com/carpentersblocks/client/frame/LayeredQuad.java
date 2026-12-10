package com.carpentersblocks.client.frame;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

import org.joml.Vector3fc;

/**
 * A baked quad and the chunk layer it draws in. Vanilla's quad has no layer of its own (the block's layer applies
 * to all of its quads), so the layer travels beside it here, and each loader's model hands the quads on in layers:
 * NeoForge as one model part per layer, Fabric through the quad emitter.
 */
public record LayeredQuad(BakedQuad quad, ChunkSectionLayer layer) {

    public Vector3fc position0() {
        return quad.position0();
    }

    public Vector3fc position1() {
        return quad.position1();
    }

    public Vector3fc position2() {
        return quad.position2();
    }

    public Vector3fc position3() {
        return quad.position3();
    }

    public Vector3fc position(int vertex) {
        return quad.position(vertex);
    }

    public long packedUV(int vertex) {
        return quad.packedUV(vertex);
    }

    public Direction direction() {
        return quad.direction();
    }

    public TextureAtlasSprite sprite() {
        return quad.sprite();
    }

    public int tintIndex() {
        return quad.tintIndex();
    }

    public boolean shade() {
        return quad.shade();
    }

    public int lightEmission() {
        return quad.lightEmission();
    }

    public boolean isTinted() {
        return quad.isTinted();
    }

    public QuadMaterial materialInfo() {
        return new QuadMaterial(quad.sprite(), layer, quad.tintIndex(), quad.shade(), quad.lightEmission());
    }
}
