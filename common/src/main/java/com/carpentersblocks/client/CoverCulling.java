package com.carpentersblocks.client;

import java.util.EnumSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import com.carpentersblocks.block.coverable.CoverableBlock;

/**
 * Faces of a covered full block that its cover would hide against the neighbour, as glass hides the faces it
 * shares with more of the same glass. Without this, a wall of covered glass shows every block's inner faces
 * through the glass.
 */
public final class CoverCulling {

    private CoverCulling() {}

    /** The faces to leave out; empty unless the frame is a full block with a base cover. */
    public static Set<Direction> hiddenFaces(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState cover = CoverableBlock.connectsAs(level, pos, state);
        if (cover == null) {
            return Set.of();
        }
        Set<Direction> hidden = EnumSet.noneOf(Direction.class);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            at.setWithOffset(pos, direction);
            BlockState neighbor = level.getBlockState(at);
            BlockState shown = CoverableBlock.connectsAs(level, at, neighbor);
            if (cover.skipRendering(shown != null ? shown : neighbor, direction)) {
                hidden.add(direction);
            }
        }
        return hidden;
    }
}
