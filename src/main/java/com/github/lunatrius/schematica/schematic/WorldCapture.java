package com.github.lunatrius.schematica.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Copies a part of a world. */
public final class WorldCapture {
    /** The blocks as they were at that moment. Making a schematic of them takes longer, and can be done on any thread. */
    public static final class Snapshot {
        private final BoundingBox box;
        private final String author;
        final Map<SectionPos, PalettedContainer<BlockState>> sections = new HashMap<>();
        private final Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
        private final List<CompoundTag> entities = new ArrayList<>();

        Snapshot(final BoundingBox box, final String author) {
            this.box = box;
            this.author = author;
        }

        public Schematic toSchematic() {
            final Schematic schematic = new Schematic(this.box.getXSpan(), this.box.getYSpan(), this.box.getZSpan());
            schematic.setAuthor(this.author);
            final BlockPos.MutableBlockPos local = new BlockPos.MutableBlockPos();
            this.sections.forEach((section, blocks) -> {
                for (int y = Math.max(this.box.minY(), section.minBlockY()); y <= Math.min(this.box.maxY(), section.maxBlockY()); y++) {
                    for (int z = Math.max(this.box.minZ(), section.minBlockZ()); z <= Math.min(this.box.maxZ(), section.maxBlockZ()); z++) {
                        for (int x = Math.max(this.box.minX(), section.minBlockX()); x <= Math.min(this.box.maxX(), section.maxBlockX()); x++) {
                            final BlockState state = blocks.get(x & 15, y & 15, z & 15);
                            if (!state.isAir()) {
                                schematic.setBlockState(local.set(x - this.box.minX(), y - this.box.minY(), z - this.box.minZ()), state);
                            }
                        }
                    }
                }
            });
            this.blockEntities.forEach(schematic::setBlockEntity);
            this.entities.forEach(schematic::addEntity);
            return schematic;
        }
    }

    private WorldCapture() {}

    /** Must run on the thread that owns the level. */
    public static Schematic capture(final Level level, final BoundingBox box, final String author) {
        return copy(level, box, author).toSchematic();
    }

    /** Must run on the thread that owns the level. Copies whole sections, which takes hardly any time. */
    public static Snapshot copy(final Level level, final BoundingBox box, final String author) {
        final BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        final Snapshot snapshot = new Snapshot(box, author);
        for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                final LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                for (int sectionY = Math.max(level.getMinSection(), box.minY() >> 4); sectionY <= Math.min(level.getMaxSection() - 1, box.maxY() >> 4); sectionY++) {
                    final LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sectionY));
                    if (!section.hasOnlyAir()) {
                        snapshot.sections.put(SectionPos.of(chunkX, sectionY, chunkZ), section.getStates().copy());
                    }
                }
                for (final BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
                    final BlockEntity blockEntity = box.isInside(pos) && level.getBlockState(pos).hasBlockEntity() ? level.getBlockEntity(pos) : null;
                    if (blockEntity != null) {
                        snapshot.blockEntities.put(pos.subtract(min), blockEntity.saveWithId(level.registryAccess()));
                    }
                }
            }
        }
        for (final Entity entity : level.getEntities((Entity) null, AABB.of(box), entity -> !(entity instanceof Player))) {
            final CompoundTag tag = new CompoundTag();
            if (entity.save(tag)) {
                final ListTag pos = new ListTag();
                pos.add(DoubleTag.valueOf(entity.getX() - min.getX()));
                pos.add(DoubleTag.valueOf(entity.getY() - min.getY()));
                pos.add(DoubleTag.valueOf(entity.getZ() - min.getZ()));
                tag.put("Pos", pos);
                snapshot.entities.add(tag);
            }
        }
        return snapshot;
    }
}
