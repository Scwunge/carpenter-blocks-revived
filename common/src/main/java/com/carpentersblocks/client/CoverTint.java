package com.carpentersblocks.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import com.carpentersblocks.block.coverable.CoverData;
import com.carpentersblocks.block.coverable.CoverableBlockEntity;
import com.carpentersblocks.block.coverable.Overlay;

/**
 * Colors the re-textured quads of a coverable block.
 * <p>
 * One block color serves every coverable block, and each tint index stands for one color the block can show: a
 * slot's cover tint (grass, leaves, water), its dye or its overlay's tint, a color the block works out itself
 * ({@link #custom}), or a fixed color ({@link #color}). The loaders register {@link #INSTANCE} for every coverable
 * block.
 */
public final class CoverTint implements BlockColor {

    /** Tint indexes a cover's own model may use; vanilla blocks use at most two. */
    private static final int COVER_TINTS = 3;
    private static final int DYE = COVER_TINTS;
    private static final int OVERLAY = COVER_TINTS + 1;
    private static final int PER_SLOT = COVER_TINTS + 2;

    /** Tint index {@code 0} is the one vanilla asks for when it colors a block's particles, so ours start at 1. */
    private static final int FIRST = 1;

    private static final int CUSTOM_BASE = FIRST + CoverData.SLOTS * PER_SLOT;
    /** Tints a block can work out itself, {@code 0} to this, exclusive. */
    public static final int CUSTOM_TINTS = 16;

    private static final int COLOR_BASE = CUSTOM_BASE + CUSTOM_TINTS;
    private static final int COLORS = 16;

    /** A color a block works out itself, as the flower pot does for its soil and plant. */
    @FunctionalInterface
    public interface Custom {
        int color(BlockState state, BlockAndTintGetter level, BlockPos pos, int tint);
    }

    /** Colors of {@link #custom} quads, by block. */
    private static final Map<Block, Custom> CUSTOM = new ConcurrentHashMap<>();
    /** Fixed colors handed out by {@link #color}, as opaque ARGB. */
    private static final int[] PALETTE = new int[COLORS];
    private static int paletteSize;

    public static final CoverTint INSTANCE = new CoverTint();

    private CoverTint() {}

    /** The cover's own tinting for one of its tint indexes, or no tint past the indexes covers may use. */
    public static int cover(int slot, int coverTintIndex) {
        return coverTintIndex >= 0 && coverTintIndex < COVER_TINTS ? FIRST + slot * PER_SLOT + coverTintIndex : -1;
    }

    /** The dye color of a slot, which replaces the cover's tint. */
    public static int dye(int slot) {
        return FIRST + slot * PER_SLOT + DYE;
    }

    /** The tint of a slot's overlay block (grass and vines). */
    public static int overlay(int slot) {
        return FIRST + slot * PER_SLOT + OVERLAY;
    }

    /** A color the block works out itself with the {@link Custom} registered for it, given {@code tint}. */
    public static int custom(int tint) {
        if (tint < 0 || tint >= CUSTOM_TINTS) {
            throw new IllegalArgumentException("Custom tint out of range: " + tint);
        }
        return CUSTOM_BASE + tint;
    }

    /** A fixed color (RGB), such as a safe light's. */
    public static synchronized int color(int rgb) {
        int argb = 0xFF000000 | rgb;
        for (int i = 0; i < paletteSize; ++i) {
            if (PALETTE[i] == argb) {
                return COLOR_BASE + i;
            }
        }
        if (paletteSize == COLORS) {
            throw new IllegalStateException("Out of fixed tint colors");
        }
        PALETTE[paletteSize] = argb;
        return COLOR_BASE + paletteSize++;
    }

    public static void registerCustom(Block block, Custom color) {
        CUSTOM.put(block, color);
    }

    /** The color vanilla gives a block's quads with {@code tintIndex} in the world, or {@code -1} for none. */
    public static int vanilla(BlockState state, int tintIndex, BlockAndTintGetter level, BlockPos pos) {
        return Minecraft.getInstance().getBlockColors().getColor(state, level, pos, tintIndex);
    }

    /**
     * The color of a quad of a coverable block, by the tint index built here. Away from the world (items, the
     * particles of a block gone) there is no color.
     */
    @Override
    public int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (level == null || pos == null) {
            return -1;
        }
        if (tintIndex == 0) {
            // Particles take the color of the cover they show (see CoverModel#particleSource)
            BlockState source = CoverModel.particleSource(level, pos);
            return source == null ? -1 : vanilla(source, 0, level, pos);
        }
        int index = tintIndex - FIRST;
        if (index < 0) {
            return -1;
        }
        if (index >= COLOR_BASE - FIRST) {
            int color = index - (COLOR_BASE - FIRST);
            return color < COLORS ? PALETTE[color] : -1;
        }
        if (index >= CUSTOM_BASE - FIRST) {
            Custom custom = CUSTOM.get(state.getBlock());
            return custom == null ? -1 : custom.color(state, level, pos, index - (CUSTOM_BASE - FIRST));
        }
        int slot = index / PER_SLOT;
        int which = index % PER_SLOT;
        if (slot >= CoverData.SLOTS || !(level.getBlockEntity(pos) instanceof CoverableBlockEntity blockEntity)) {
            return -1;
        }
        CoverData data = blockEntity.getCoverData();
        if (which < COVER_TINTS) {
            BlockState cover = data.cover(slot);
            return cover == null ? -1 : vanilla(cover, which, level, pos);
        }
        if (which == DYE) {
            DyeColor dye = data.dye(slot);
            return dye == null ? -1 : 0xFF000000 | dye.getFireworkColor();
        }
        Overlay overlay = data.overlay(slot);
        return overlay == null ? -1 : vanilla(overlay.block().defaultBlockState(), 0, level, pos);
    }
}
