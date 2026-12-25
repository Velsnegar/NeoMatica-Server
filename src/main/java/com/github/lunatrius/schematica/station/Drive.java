package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A block that lets the rotation of another mod do the work of the fuel. */
public interface Drive {
    /** What the drives of a station do together. */
    enum State {
        NONE,
        /** Still, too slow or without enough force. */
        STOPPED,
        TURNING
    }

    /** Whether a station or a cable on that side is connected. */
    boolean hasPlug(BlockState state, Direction side);

    /** Whether it turns fast enough right now. */
    boolean isTurning(Level level, BlockPos pos);

    /** Called again and again while it belongs to a station: the better the upgrade, the more force it needs. */
    void setLoad(Level level, BlockPos pos, int upgrade);

    /** To be called when such a block appears, disappears or turns to another side. */
    static void changed(final Level level, final BlockPos pos) {
        Stations.networkChanged(level, pos);
    }
}
