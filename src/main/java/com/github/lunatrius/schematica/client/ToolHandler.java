package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.client.AreaSelection.Part;

import com.github.lunatrius.schematica.client.gui.Ui;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.station.WrenchUse;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** The tool item (a stick), with the controls players know from Litematica. */
public final class ToolHandler {
    private static final double RANGE = 200;

    public enum Mode { SELECT_AREA, MOVE_SCHEMATIC }

    private static final int HOVER_TICKS = 40;

    private static Mode mode = Mode.SELECT_AREA;
    /** How much longer the player stays at the same height. */
    private static int hoverTicks;

    private ToolHandler() {}

    public static boolean isActive() {
        final LocalPlayer player = Minecraft.getInstance().player;
        return player != null && ClientConfig.TOOL_ENABLED.get() && ClientConfig.isToolItem(player.getMainHandItem().getItem());
    }

    public static Mode getMode() {
        return mode;
    }

    static void onMouseButton(final InputEvent.MouseButton.Pre event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS || minecraft.screen != null || minecraft.getOverlay() != null
                || minecraft.level == null || minecraft.player == null || !minecraft.mouseHandler.isMouseGrabbed()) {
            return;
        }
        if (isActive()) {
            if (minecraft.options.keyAttack.matchesMouse(event.getButton())) {
                primary();
            } else if (minecraft.options.keyUse.matchesMouse(event.getButton())) {
                if (isTakingOff(minecraft)) {
                    return;
                }
                secondary();
            } else if (minecraft.options.keyPickItem.matchesMouse(event.getButton())) {
                middle();
            } else {
                return;
            }
            event.setCanceled(true);
        } else if (minecraft.options.keyPickItem.matchesMouse(event.getButton()) && !Screen.hasShiftDown() && PreviewPicker.pickIfInFront()) {
            event.setCanceled(true);
        }
    }

    /** A station or a cable right in front of the player, which the wrench takes off. */
    private static boolean isTakingOff(final Minecraft minecraft) {
        return minecraft.options.keyShift.isDown() && WrenchUse.isWrench(minecraft.player.getMainHandItem())
                && minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && WrenchUse.canTakeOff(minecraft.level.getBlockState(hit.getBlockPos()));
    }

    static void onScroll(final InputEvent.MouseScrollingEvent event) {
        if (isActive() && scroll(event.getScrollDeltaY() + event.getScrollDeltaX(), Screen.hasControlDown(), Screen.hasAltDown(), Screen.hasShiftDown())) {
            event.setCanceled(true);
        }
    }

    /** Returns false if the wheel should do what it normally does. */
    static boolean scroll(final double delta, final boolean control, final boolean alt, final boolean shift) {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || delta == 0 || !control && !alt && !shift) {
            return false;
        }
        if (control) {
            mode = Mode.values()[Math.floorMod(mode.ordinal() + (delta > 0 ? 1 : -1), Mode.values().length)];
            return true;
        }
        return onFace(player, alt, delta > 0 ? 1 : -1);
    }

    /**
     * Pushes the face under the crosshair away, or pulls it closer. The schematic goes with it, the area changes its size.
     * Without push, the schematic is mirrored at that face instead. Returns false if there is nothing to do.
     */
    private static boolean onFace(final LocalPlayer player, final boolean push, final int amount) {
        final FaceTarget onArea = areaFace(player);
        final FaceTarget onSchematic = schematicFace(player, onArea);
        final Placement placement = ClientSchematic.get();
        if (onSchematic != null && !push) {
            placement.mirror(onSchematic.face().getAxis());
            hoverTicks = HOVER_TICKS;
        } else if (onSchematic != null) {
            placement.setOrigin(placement.getOrigin().relative(onSchematic.away(), amount));
        } else if (onArea != null && push) {
            AreaSelection.moveFace(onArea.face(), onArea.away(), amount);
        } else {
            return false;
        }
        return true;
    }

    /** Only what the player can see: the selection is not drawn while the schematic is being moved. */
    @Nullable
    private static FaceTarget areaFace(final LocalPlayer player) {
        final AABB area = mode == Mode.SELECT_AREA ? AreaSelection.getTargetBox() : null;
        return area == null ? null : FaceTarget.find(area, player.getEyePosition(), player.getViewVector(1), RANGE);
    }

    /** @param onArea what is in front of the schematic if it is nearer */
    @Nullable
    private static FaceTarget schematicFace(final LocalPlayer player, @Nullable final FaceTarget onArea) {
        final Placement placement = ClientSchematic.get();
        final FaceTarget face = placement == null || !placement.isVisible() || !placement.isHere() ? null
                : FaceTarget.find(placement.getBounds(), player.getEyePosition(), player.getViewVector(1), RANGE);
        return face == null || onArea != null && onArea.distance() <= face.distance() ? null : face;
    }

    /**
     * The key for mirroring also makes a flying player sink, which would take the top out of sight. So it does not for a
     * moment while a face of the schematic is under the crosshair.
     */
    static void onMovementInput(final MovementInputUpdateEvent event) {
        if (!event.getInput().shiftKeyDown || !(event.getEntity() instanceof LocalPlayer player) || !player.getAbilities().flying) {
            hoverTicks = HOVER_TICKS;
        } else if (hoverTicks > 0 && isActive() && schematicFace(player, areaFace(player)) != null) {
            hoverTicks--;
            event.getInput().shiftKeyDown = false;
        }
    }

    private static void primary() {
        if (mode == Mode.SELECT_AREA) {
            placeCorner(Part.CORNER_1);
        }
    }

    private static void secondary() {
        if (mode == Mode.SELECT_AREA) {
            placeCorner(Part.CORNER_2);
        } else if (ClientSchematic.get() != null) {
            // On top of the block clicked, or in its place while sneaking.
            final BlockPos pos = target(!Minecraft.getInstance().player.isShiftKeyDown());
            if (pos != null) {
                ClientSchematic.get().setOrigin(pos);
            }
        }
    }

    private static void placeCorner(final Part corner) {
        // The block clicked, or the space in front of it while sneaking.
        final BlockPos pos = target(Minecraft.getInstance().player.isShiftKeyDown());
        if (pos != null) {
            AreaSelection.setCorner(corner, pos);
            // The wheel moves the faces of the area unless the player chooses a corner.
            AreaSelection.select(Part.WHOLE);
        }
    }

    @Nullable
    private static BlockPos target(final boolean inFront) {
        final LocalPlayer player = Minecraft.getInstance().player;
        final Vec3 eye = player.getEyePosition();
        final BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(1).scale(RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return null;
        }
        return inFront ? hit.getBlockPos().relative(hit.getDirection()) : hit.getBlockPos();
    }

    private static void middle() {
        if (mode == Mode.SELECT_AREA) {
            if (Minecraft.getInstance().player.isShiftKeyDown()) {
                AreaSelection.clear();
            } else {
                selectPart();
            }
        } else if (mode == Mode.MOVE_SCHEMATIC && ClientSchematic.get() != null) {
            if (Minecraft.getInstance().player.isShiftKeyDown()) {
                ClientSchematic.get().mirror(Minecraft.getInstance().player);
            } else {
                ClientSchematic.get().rotate();
            }
        }
    }

    /** Picks the corner under the crosshair, even behind blocks, or else the whole area. */
    private static void selectPart() {
        final LocalPlayer player = Minecraft.getInstance().player;
        final Vec3 eye = player.getEyePosition();
        final Vec3 end = eye.add(player.getViewVector(1).scale(RANGE));
        Part nearest = Part.WHOLE;
        double distance = Double.MAX_VALUE;
        for (final Part corner : new Part[] { Part.CORNER_1, Part.CORNER_2 }) {
            final BlockPos pos = AreaSelection.getCorner(corner);
            final Vec3 hit = pos == null ? null : new AABB(pos).clip(eye, end).orElse(null);
            if (hit != null && hit.distanceToSqr(eye) < distance) {
                nearest = corner;
                distance = hit.distanceToSqr(eye);
            }
        }
        AreaSelection.select(nearest);
    }

    static void onRenderGui(final RenderGuiEvent.Post event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.screen != null || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        final List<Component> lines = new ArrayList<>();
        if (isActive()) {
            describe(lines);
        }

        if (lines.isEmpty()) {
            return;
        }
        final int width = lines.stream().mapToInt(minecraft.font::width).max().orElse(0);
        Ui.box(event.getGuiGraphics(), 4, 4, width + 13, lines.size() * 11 + 7, 0xB01B212C, 0xB00A0D13);
        event.getGuiGraphics().fill(5, 5, 7, lines.size() * 11 + 10, Ui.ACCENT);
        int y = 8;
        for (final Component line : lines) {
            event.getGuiGraphics().drawString(minecraft.font, line, 11, y, 0xFFFFFF);
            y += 11;
        }
    }

    private static void describe(final List<Component> lines) {
        lines.add(text(switch (mode) {
            case SELECT_AREA -> "mode.select";
            case MOVE_SCHEMATIC -> "mode.move";

        }).withStyle(ChatFormatting.GREEN));
        if (mode == Mode.SELECT_AREA) {
            lines.add(position("corner1", AreaSelection.getCorner(Part.CORNER_1)).withStyle(ChatFormatting.RED));
            lines.add(position("corner2", AreaSelection.getCorner(Part.CORNER_2)).withStyle(ChatFormatting.BLUE));
            final BoundingBox box = AreaSelection.getBox();
            if (box != null) {
                lines.add(text("size", box.getXSpan(), box.getYSpan(), box.getZSpan()));
            }
            lines.add(text("moving", text(switch (AreaSelection.getSelected()) {
                case WHOLE -> "part.whole";
                case CORNER_1 -> "part.corner1";
                case CORNER_2 -> "part.corner2";
            })));
            lines.add(hint("hint.corners"));
            lines.add(hint("hint.part"));
            lines.add(hint("hint.clear"));
            lines.add(text("hint.save", KeyBindings.SAVE.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
        } else {
            final Placement placement = ClientSchematic.get();
            lines.add(placement == null ? Component.translatable("schematica.gui.noschematic") : position("origin", placement.getOrigin()));
            lines.add(hint("hint.place"));
            lines.add(hint("hint.turn"));
            final FaceTarget face = schematicFace(Minecraft.getInstance().player, null);
            lines.add(hint(face == null ? "hint.mirror" : "hint.mirror." + face.face().getAxis().getName()));
        }
        lines.add(hint("hint.nudge"));
        lines.add(hint("hint.mode"));
    }

    private static MutableComponent position(final String key, @Nullable final BlockPos pos) {
        return text(key, pos == null ? "-" : pos.toShortString());
    }

    private static Component hint(final String key) {
        return text(key).withStyle(ChatFormatting.GRAY);
    }

    private static MutableComponent text(final String key, final Object... args) {
        return Component.translatable("schematica.tool." + key, args);
    }
}
