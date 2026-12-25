package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.Skin;
import com.github.lunatrius.schematica.station.StationNetwork;
import com.github.lunatrius.schematica.station.StationNetwork.Frame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.Map;

/** The frame around a building in progress, with the head that puts the blocks in place. Nothing of it is really there. */
public final class FrameRenderer {
    /** The server repeats itself every second. After this long without a word, the print is over or far away. */
    private static final int EXPIRE_TICKS = 60;
    /** Longer beams get longer pieces instead of more. */
    private static final int MAX_PIECES = 32;
    private static final Map<BlockPos, Print> PRINTS = new HashMap<>();
    private static int ticks;

    private static final class Print {
        private Frame frame;
        private Vec3 from;
        private Vec3 to;
        private float start;
        private int seen;

        /** Where the tip of the head is. */
        private Vec3 head(final float time) {
            return this.from.lerp(this.to, Math.clamp((time - this.start) / Math.max(1, this.frame.ticks()), 0, 1));
        }
    }

    private FrameRenderer() {}

    public static void register() {
        StationNetwork.frameHandler = FrameRenderer::update;
    }

    private static void update(final Frame frame) {
        if (frame.ticks() < 0) {
            PRINTS.remove(frame.station());
            return;
        }
        final float time = ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        final Vec3 target = Vec3.atBottomCenterOf(frame.head()).add(0, 1, 0);
        Print print = PRINTS.get(frame.station());
        if (print == null || !print.frame.origin().equals(frame.origin())) {
            print = new Print();
            print.from = target;
            print.to = target;
            PRINTS.put(frame.station().immutable(), print);
        } else if (!target.equals(print.to)) {
            print.from = print.head(time);
            print.to = target;
            print.start = time;
        }
        print.frame = frame;
        print.seen = ticks;
    }

    public static void onTick() {
        if (!Minecraft.getInstance().isPaused()) {
            ticks++;
            PRINTS.values().removeIf(print -> ticks - print.seen > EXPIRE_TICKS);
        }
    }

    public static void clear() {
        PRINTS.clear();
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || PRINTS.isEmpty()) {
            return;
        }
        final long begin = Perf.begin();
        final float time = ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        SchematicRenderer.withCamera(event, () -> {
            for (final Print print : PRINTS.values()) {
                final Frame frame = print.frame;
                final AABB bounds = AABB.encapsulatingFullBlocks(frame.origin(), frame.origin().offset(frame.size())).inflate(2, 4, 2);
                if (event.getFrustum().isVisible(bounds)) {
                    draw(print, print.head(time), time, event.getCamera().getPosition());
                }
            }
        });
        Perf.FRAMES.end(begin);
    }

    private static void draw(final Print print, final Vec3 head, final float time, final Vec3 camera) {
        final Frame frame = print.frame;
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final RenderType type = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
        final Painter beam = new Painter(buffers.getBuffer(type), sprite("frame", frame.skin()), camera);
        final double x0 = frame.origin().getX() - 0.75;
        final double y0 = frame.origin().getY();
        final double z0 = frame.origin().getZ() - 0.75;
        final double x1 = frame.origin().getX() + frame.size().getX() + 0.75;
        final double z1 = frame.origin().getZ() + frame.size().getZ() + 0.75;
        final double top = y0 + frame.size().getY() + 2.5;
        final double r = 0.2;
        for (final double x : new double[] { x0, x1 }) {
            for (final double z : new double[] { z0, z1 }) {
                beam.box(x - r, y0, z - r, x + r, top + r, z + r, Direction.Axis.Y);
            }
            beam.box(x - r, top - r, z0 + r, x + r, top + r, z1 - r, Direction.Axis.Z);
        }
        for (final double z : new double[] { z0, z1 }) {
            beam.box(x0 + r, top - r, z - r, x1 - r, top + r, z + r, Direction.Axis.X);
        }

        // Triangles in the upper corners, against the wall of air on each side and flat on top.
        final double reach = Math.clamp(Math.min(top - y0, Math.min(x1 - x0, z1 - z0)) / 3, 0.8, 4);
        final double thin = 0.09;
        for (final double x : new double[] { x0, x1 }) {
            final double inX = x + (x == x0 ? reach : -reach);
            for (final double z : new double[] { z0, z1 }) {
                final double inZ = z + (z == z0 ? reach : -reach);
                beam.strut(new Vec3(x, top - reach, z), new Vec3(inX, top, z), thin);
                beam.strut(new Vec3(x, top - reach, z), new Vec3(x, top, inZ), thin);
                beam.strut(new Vec3(inX, top, z), new Vec3(x, top, inZ), thin);
            }
        }

        // The bridge runs along z, the carriage along the bridge, and the arm goes down to the block.
        final double s = 0.14;
        beam.box(x0 + r, top + r, head.z - s, x1 - r, top + r + 2 * s, head.z + s, Direction.Axis.X);
        final Painter part = new Painter(buffers.getBuffer(type), sprite("head", frame.skin()), camera);
        for (final double x : new double[] { x0, x1 }) {
            for (final double z : new double[] { z0, z1 }) {
                part.box(x - 0.6, y0 + 0.01, z - 0.6, x + 0.6, y0 + 0.2, z + 0.6, Direction.Axis.Y);
                part.box(x - 0.36, y0 + 0.2, z - 0.36, x + 0.36, y0 + 0.5, z + 0.36, Direction.Axis.Y);
            }
            // The counterweight outside goes up when the arm goes down.
            final double out = x + (x == x0 ? -0.7 : 0.7);
            final double weight = Math.clamp(y0 + top - head.y - 0.5, y0 + 0.8, Math.max(y0 + 0.8, top - 1.8));
            part.box(Math.min(x, out) - 0.08, top + 0.3, head.z - 0.08, Math.max(x, out) + 0.08, top + 0.46, head.z + 0.08, Direction.Axis.X);
            beam.box(out - 0.04, weight + 1, head.z - 0.04, out + 0.04, top + 0.3, head.z + 0.04, Direction.Axis.Y);
            part.box(out - 0.28, weight, head.z - 0.28, out + 0.28, weight + 1, head.z + 0.28, Direction.Axis.Y);
        }
        part.box(x0 - 0.3, top - 0.25, head.z - 0.35, x0 + 0.3, top + 0.6, head.z + 0.35, Direction.Axis.Y);
        part.box(x1 - 0.3, top - 0.25, head.z - 0.35, x1 + 0.3, top + 0.6, head.z + 0.35, Direction.Axis.Y);
        part.box(head.x - 0.35, top - 0.05, head.z - 0.35, head.x + 0.35, top + 0.65, head.z + 0.35, Direction.Axis.Y);
        // It dips a little with each block.
        final double tip = head.y + 0.15 + 0.08 * Math.abs(Math.sin(time * 0.35));
        beam.box(head.x - 0.09, tip + 0.6, head.z - 0.09, head.x + 0.09, Math.max(tip + 0.6, top), head.z + 0.09, Direction.Axis.Y);
        part.box(head.x - 0.3, tip + 0.25, head.z - 0.3, head.x + 0.3, tip + 0.75, head.z + 0.3, Direction.Axis.Y);
        part.box(head.x - 0.1, tip, head.z - 0.1, head.x + 0.1, tip + 0.25, head.z + 0.1, Direction.Axis.Y);
        buffers.endBatch(type);
    }

    private static TextureAtlasSprite sprite(final String part, final Skin skin) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "block/print_" + part + "_" + skin.getSerializedName()));
    }

    /** Draws boxes whose texture is repeated along one axis. */
    private record Painter(VertexConsumer out, TextureAtlasSprite sprite, Vec3 camera) {
        private static final PoseStack.Pose POSE = new PoseStack().last();
        /** As bright as the sky allows, and never quite dark. */
        private static final int LIGHT = LightTexture.pack(9, 15);

        void box(final double x0, final double y0, final double z0, final double x1, final double y1, final double z1, final Direction.Axis along) {
            final double length = along.choose(x1 - x0, y1 - y0, z1 - z0);
            if (length <= 0) {
                return;
            }
            final int pieces = Math.clamp((int) Math.ceil(length), 1, MAX_PIECES);
            for (int i = 0; i < pieces; i++) {
                final double a = length * i / pieces;
                final double b = length * (i + 1) / pieces;
                final AABB piece = switch (along) {
                    case X -> new AABB(x0 + a, y0, z0, x0 + b, y1, z1);
                    case Y -> new AABB(x0, y0 + a, z0, x1, y0 + b, z1);
                    case Z -> new AABB(x0, y0, z0 + a, x1, y1, z0 + b);
                };
                for (final Direction side : Direction.values()) {
                    final boolean end = side.getAxis() == along;
                    if (!end || i == (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 0 : pieces - 1)) {
                        face(piece.move(this.camera.reverse()), side, along);
                    }
                }
            }
        }

        /** A thin beam in any direction. */
        void strut(final Vec3 from, final Vec3 to, final double r) {
            final Vec3 way = to.subtract(from);
            final Vec3 along = way.normalize();
            final Vec3 side = Math.abs(along.y) > 0.99 ? new Vec3(1, 0, 0) : along.cross(new Vec3(0, 1, 0)).normalize();
            final Vec3 up = side.cross(along);
            final int pieces = Math.clamp((int) Math.ceil(way.length()), 1, MAX_PIECES);
            for (int i = 0; i < pieces; i++) {
                final Vec3 a = from.add(way.scale((double) i / pieces)).subtract(this.camera);
                final Vec3 b = from.add(way.scale((double) (i + 1) / pieces)).subtract(this.camera);
                for (final Vec3 normal : new Vec3[] { side, up, side.reverse(), up.reverse() }) {
                    final Vec3 out = normal.scale(r);
                    final Vec3 u = along.cross(normal).scale(r);
                    corner(a.add(out).subtract(u), 0, 1, normal);
                    corner(a.add(out).add(u), 1, 1, normal);
                    corner(b.add(out).add(u), 1, 0, normal);
                    corner(b.add(out).subtract(u), 0, 0, normal);
                }
            }
        }

        private void face(final AABB box, final Direction side, final Direction.Axis along) {
            // Two directions within the face, so that u x v points outwards.
            final Vec3 normal = Vec3.atLowerCornerOf(side.getNormal());
            final Vec3 size = new Vec3(box.getXsize(), box.getYsize(), box.getZsize());
            final boolean lengthwise = side.getAxis() != along;
            final Vec3 v = Vec3.atLowerCornerOf(Direction.get(Direction.AxisDirection.POSITIVE, lengthwise ? along : other(side.getAxis())).getNormal());
            final Vec3 u = v.cross(normal);
            final Vec3 halfU = u.multiply(size).scale(0.5);
            final Vec3 halfV = v.multiply(size).scale(0.5);
            final Vec3 middle = box.getCenter().add(normal.multiply(size).scale(0.5));
            corner(middle.subtract(halfU).subtract(halfV), 0, 1, normal);
            corner(middle.add(halfU).subtract(halfV), 1, 1, normal);
            corner(middle.add(halfU).add(halfV), 1, 0, normal);
            corner(middle.subtract(halfU).add(halfV), 0, 0, normal);
        }

        private static Direction.Axis other(final Direction.Axis axis) {
            return axis == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        }

        private void corner(final Vec3 at, final float u, final float v, final Vec3 normal) {
            this.out.addVertex(POSE, (float) at.x, (float) at.y, (float) at.z).setColor(-1).setUv(this.sprite.getU(u), this.sprite.getV(v))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(POSE, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }
}
