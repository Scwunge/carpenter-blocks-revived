package com.carpentersblocks.client.frame;

import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** What a quad is drawn with: its sprite, the chunk layer it draws in, its tint index, shading and light emission. */
public record QuadMaterial(TextureAtlasSprite sprite, ChunkSectionLayer layer, int tintIndex, boolean shade,
        int lightEmission) {

    public boolean isTinted() {
        return tintIndex != -1;
    }
}
