package com.github.lunatrius.schematica.client;


import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.schematic.BlockSwaps;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.github.lunatrius.schematica.schematic.SchematicTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;

/** A schematic placed in the world, with how much of it is shown. */
public final class Placement {
    private final String name;
    private final Materials materials;
    /** As it was loaded. The one in use is made from this by exchanging blocks, then mirroring, then turning it upside down, then turning. */
    private final Schematic original;
    private final Map<String, Block> swaps;
    private boolean mirrored;
    private boolean upsideDown;
    private int turns;
    private Schematic schematic;
    private BlockPos origin = BlockPos.ZERO;
    /** Where the origin belongs to. The same coordinates in another dimension are a different place. */
    @Nullable
    private ResourceKey<Level> dimension;
    private LayerMode layerMode = LayerMode.ALL;
    private int layer;
    private boolean visible = true;
    /** An odd number of quarter turns so far. */
    private boolean sideways;

    Placement(final String name, final Schematic schematic) {
        this.name = name;
        this.original = schematic;
        this.swaps = SwapStore.read(name);
        this.schematic = BlockSwaps.apply(schematic, this.swaps);
        this.materials = new Materials(name, this.schematic);
    }

    public String getName() {
        return this.name;
    }

    public Schematic getOriginal() {
        return this.original;
    }

    /** The replacement for each exchanged block, by the name of the original. Air leaves the block out. */
    public Map<String, Block> getSwaps() {
        return Collections.unmodifiableMap(this.swaps);
    }

    /** @param target null to use the original block again */
    public void swap(final String source, @Nullable final Block target) {
        if (target == null) {
            this.swaps.remove(source);
        } else {
            this.swaps.put(source, target);
        }
        SwapStore.write(this.name, this.swaps);
        remake();
    }

    /** Returns how many blocks were left out because they would fall off upside down. */
    private int remake() {
        Schematic result = BlockSwaps.apply(this.original, this.swaps);
        if (this.mirrored) {
            result = SchematicTransform.mirror(result, Direction.Axis.X);
        }
        int lost = 0;
        if (this.upsideDown) {
            final int before = result.countBlocks();
            result = SchematicTransform.mirror(result, Direction.Axis.Y);
            lost = before - result.countBlocks();
        }
        for (int i = 0; i < this.turns; i++) {
            result = SchematicTransform.rotate(result);
        }
        this.materials.update(result);
        replace(result);
        return lost;
    }

    public Schematic getSchematic() {
        return this.schematic;
    }

    public Materials getMaterials() {
        return this.materials;
    }

    public BlockPos getOrigin() {
        return this.origin;
    }

    public AABB getBounds() {
        return AABB.encapsulatingFullBlocks(this.origin, this.origin.offset(this.schematic.getSize()).offset(-1, -1, -1));
    }

    public LayerMode getLayerMode() {
        return this.layerMode;
    }

    public int getLayer() {
        return this.layer;
    }

    public boolean isVisible() {
        return this.visible;
    }

    public boolean showsLayer(final int localY) {
        return this.layerMode.shows(localY, this.layer);
    }

    /** Whether the player is in the dimension the schematic was placed in. */
    public boolean isHere() {
        final Level level = Minecraft.getInstance().level;
        return level != null && level.dimension().equals(this.dimension);
    }

    /** Moves it within the dimension the player is in, or into it. */
    public void setOrigin(final BlockPos origin) {
        final Level level = Minecraft.getInstance().level;
        if (!origin.equals(this.origin) || !isHere()) {
            this.dimension = level == null ? null : level.dimension();
            this.origin = origin.immutable();
            SchematicRenderer.refresh();
        }
    }

    /** A quarter turn clockwise around its own centre. */
    public void rotate() {
        final int difference = this.schematic.getWidth() - this.schematic.getLength();
        // Rounded so that the second turn takes back exactly what the first one moved.
        final int shift = this.sideways ? -Math.floorDiv(-difference, 2) : Math.floorDiv(difference, 2);
        this.sideways = !this.sideways;
        this.turns = this.turns + 1 & 3;
        this.origin = this.origin.offset(shift, 0, -shift);
        replace(SchematicTransform.rotate(this.schematic));
    }

    /** Swaps left and right as seen by the player. */
    public void mirror(final Player player) {
        mirror(player.getDirection().getClockWise().getAxis());
    }

    /** Swaps both ends of an axis of the world. Doing it again takes it back. */
    public void mirror(final Direction.Axis axis) {
        if (axis == Direction.Axis.Y) {
            this.upsideDown = !this.upsideDown;
            final int lost = remake();
            final Player player = Minecraft.getInstance().player;
            if (lost > 0 && player != null) {
                player.displayClientMessage(Component.translatable("schematica.message.unsupported", lost), true);
            }
            return;
        }
        // Mirroring a turned building is the same as turning the mirrored one the other way. Mirroring along Z is
        // the same as along X and half a turn.
        this.mirrored = !this.mirrored;
        this.turns = (axis == Direction.Axis.X ? 4 : 2) - this.turns & 3;
        replace(SchematicTransform.mirror(this.schematic, axis));
    }

    private void replace(final Schematic transformed) {
        this.schematic = transformed;
        SchematicRenderer.rebuild();
    }

    public void setLayerMode(final LayerMode layerMode) {
        this.layerMode = layerMode;
        SchematicRenderer.refresh();
    }

    public void setLayer(final int layer) {
        final int clamped = Mth.clamp(layer, 0, this.schematic.getHeight() - 1);
        if (clamped != this.layer) {
            this.layer = clamped;
            SchematicRenderer.refresh();
        }
    }

    public void toggleVisible() {
        this.visible = !this.visible;
    }

    /** Puts the nearest corner next to the player, in the quarter they are looking at. */
    public void moveTo(final Player player) {
        final BlockPos feet = player.blockPosition();
        final int width = this.schematic.getWidth();
        final int length = this.schematic.getLength();
        setOrigin(switch (Mth.floor(player.getYRot() / 90) & 3) {
            case 0 -> feet.offset(-width, 0, 1);
            case 1 -> feet.offset(-width, 0, -length);
            case 2 -> feet.offset(1, 0, -length);
            default -> feet.offset(1, 0, 1);
        });
    }
}
