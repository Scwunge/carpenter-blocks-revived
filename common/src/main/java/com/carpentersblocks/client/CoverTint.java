package com.carpentersblocks.client;

import java.util.AbstractList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.carpentersblocks.block.coverable.CoverData;
import com.carpentersblocks.block.coverable.CoverableBlockEntity;
import com.carpentersblocks.block.coverable.Overlay;

/**
 * Colors the re-textured quads of a coverable block.
 * <p>
 * Blocks color their quads through a list of tint sources, one per tint index, so each index here stands for one
 * color the block can show: a slot's cover tint (grass, leaves, water), its dye or its overlay's tint, a color the
 * block works out itself ({@link #custom}), or a fixed color ({@link #color}). {@link #SOURCES} is that list, which
 * the loaders register for every coverable block.
 */
public final class CoverTint {

    /** Tint indexes a cover's own model may use; vanilla blocks use at most two. */
    private static final int COVER_TINTS = 3;
    private static final int DYE = COVER_TINTS;
    private static final int OVERLAY = COVER_TINTS + 1;
    private static final int PER_SLOT = COVER_TINTS + 2;

    private static final int CUSTOM_BASE = CoverData.SLOTS * PER_SLOT;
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

    /** The tint sources of every coverable block, indexed by the tint indexes built here. */
    public static final List<BlockTintSource> SOURCES = new AbstractList<>() {
        private final BlockTintSource[] sources = createSources();

        @Override
        public BlockTintSource get(int index) {
            return sources[index];
        }

        @Override
        public int size() {
            return sources.length;
        }
    };

    private CoverTint() {}

    /** The cover's own tinting for one of its tint indexes, or no tint past the indexes covers may use. */
    public static int cover(int slot, int coverTintIndex) {
        return coverTintIndex >= 0 && coverTintIndex < COVER_TINTS ? slot * PER_SLOT + coverTintIndex : -1;
    }

    /** The dye color of a slot, which replaces the cover's tint. */
    public static int dye(int slot) {
        return slot * PER_SLOT + DYE;
    }

    /** The tint of a slot's overlay block (grass and vines). */
    public static int overlay(int slot) {
        return slot * PER_SLOT + OVERLAY;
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
        BlockTintSource source = Minecraft.getInstance().getBlockColors().getTintSource(state, tintIndex);
        return source == null ? -1 : source.colorInWorld(state, level, pos);
    }

    /** Whether vanilla tints a block's quads with {@code tintIndex}. */
    public static boolean isTinted(BlockState state, int tintIndex) {
        return Minecraft.getInstance().getBlockColors().getTintSource(state, tintIndex) != null;
    }

    private static BlockTintSource[] createSources() {
        BlockTintSource[] sources = new BlockTintSource[COLOR_BASE + COLORS];
        for (int slot = 0; slot < CoverData.SLOTS; ++slot) {
            for (int tint = 0; tint < COVER_TINTS; ++tint) {
                sources[slot * PER_SLOT + tint] = coverSource(slot, tint);
            }
            sources[slot * PER_SLOT + DYE] = dyeSource(slot);
            sources[slot * PER_SLOT + OVERLAY] = overlaySource(slot);
        }
        for (int tint = 0; tint < CUSTOM_TINTS; ++tint) {
            sources[CUSTOM_BASE + tint] = customSource(tint);
        }
        for (int i = 0; i < COLORS; ++i) {
            int index = i;
            sources[COLOR_BASE + i] = state -> PALETTE[index];
        }
        return sources;
    }

    /** A tint source that reads the cover data at the position; uncolored away from the world. */
    private interface InWorld extends BlockTintSource {
        @Override
        default int color(BlockState state) {
            return -1;
        }

        @Override
        default int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof CoverableBlockEntity blockEntity
                    ? colorOf(blockEntity.getCoverData(), state, level, pos)
                    : -1;
        }

        /** Particles take the color of the cover they show (see {@link CoverModel#particleSource}). */
        @Override
        default int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            BlockState source = CoverModel.particleSource(level, pos);
            BlockTintSource tint = source == null ? null
                    : Minecraft.getInstance().getBlockColors().getTintSource(source, 0);
            return tint == null ? -1 : tint.colorAsTerrainParticle(source, level, pos);
        }

        int colorOf(CoverData data, BlockState state, BlockAndTintGetter level, BlockPos pos);
    }

    private static BlockTintSource coverSource(int slot, int tint) {
        return (InWorld) (data, state, level, pos) -> {
            BlockState cover = data.cover(slot);
            return cover == null ? -1 : vanilla(cover, tint, level, pos);
        };
    }

    private static BlockTintSource dyeSource(int slot) {
        return (InWorld) (data, state, level, pos) -> {
            DyeColor dye = data.dye(slot);
            return dye == null ? -1 : 0xFF000000 | dye.getFireworkColor();
        };
    }

    private static BlockTintSource overlaySource(int slot) {
        return (InWorld) (data, state, level, pos) -> {
            Overlay overlay = data.overlay(slot);
            return overlay == null ? -1 : vanilla(overlay.block().defaultBlockState(), 0, level, pos);
        };
    }

    private static BlockTintSource customSource(int tint) {
        return new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return -1;
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                Custom custom = CUSTOM.get(state.getBlock());
                return custom == null ? -1 : custom.color(state, level, pos, tint);
            }
        };
    }
}
