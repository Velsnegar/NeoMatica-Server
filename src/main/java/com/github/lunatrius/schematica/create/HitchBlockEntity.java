package com.github.lunatrius.schematica.create;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Loads the network of Create as much as the upgrade of its station asks for. */
public class HitchBlockEntity extends KineticBlockEntity {
    /** A station tells its upgrade every second. After this long without one, the hitch belongs to no station any more. */
    private static final int FORGET_TICKS = 100;

    private int upgrade;
    private int forgetIn = FORGET_TICKS;

    public HitchBlockEntity(final BlockPos pos, final BlockState state) {
        super(CreateSupport.HITCH_ENTITY.get(), pos, state);
    }

    void setLoad(final int newUpgrade) {
        this.forgetIn = FORGET_TICKS;
        if (newUpgrade == this.upgrade) {
            return;
        }
        this.upgrade = newUpgrade;
        final float stress = calculateStressApplied();
        if (hasNetwork()) {
            getOrCreateNetwork().updateStressFor(this, stress);
        }
        setChanged();
        sendData();
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level.isClientSide && this.upgrade > 0 && --this.forgetIn <= 0) {
            setLoad(0);
        }
    }

    @Override
    public float calculateStressApplied() {
        this.lastStressApplied = ServerConfig.stress(this.upgrade);
        return this.lastStressApplied;
    }

    @Override
    protected void write(final CompoundTag tag, final HolderLookup.Provider registries, final boolean clientPacket) {
        tag.putInt("Upgrade", this.upgrade);
        super.write(tag, registries, clientPacket);
    }

    @Override
    protected void read(final CompoundTag tag, final HolderLookup.Provider registries, final boolean clientPacket) {
        this.upgrade = Math.clamp(tag.getInt("Upgrade"), 0, ServerConfig.LEVELS - 1);
        super.read(tag, registries, clientPacket);
    }
}
