package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.ReplaceMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/** The slots of a station and the buttons, which the game sends to the server only while the menu is open. */
public class StationMenu extends AbstractContainerMenu {
    public static final int FUEL_X = 12;
    public static final int UPGRADE_X = 12;
    public static final int FUEL_Y = 38;
    public static final int UPGRADE_Y = 76;
    public static final int INVENTORY_X = 38;
    public static final int INVENTORY_Y = 148;
    private static final int STATUS_INTERVAL = 4;
    private static final int MATERIALS_INTERVAL = 20;

    /** What the buttons do. The order is part of the protocol. */
    public enum Action {
        PAUSE, RESUME, CANCEL, SKIP, RETRY, SKIN, PROTECT, KEEP_SOLID, SOLID_WITH_SOLID, SOLID_WITH_ANY, SOLID_WITH_EMPTY;

        public static Action of(final ReplaceMode mode) {
            return valueOf(mode.name());
        }

        @Nullable
        ReplaceMode mode() {
            return ordinal() < KEEP_SOLID.ordinal() ? null : ReplaceMode.valueOf(name());
        }
    }

    public final BlockPos pos;
    private final ContainerLevelAccess access;
    @Nullable
    private final StationBlockEntity station;
    private final Player player;
    private int ticks;

    /** On the client. */
    StationMenu(final int id, final Inventory inventory, final BlockPos pos) {
        this(id, inventory, pos, StationBlockEntity.newItems(() -> {}), null);
    }

    StationMenu(final int id, final Inventory inventory, final StationBlockEntity station) {
        this(id, inventory, station.getBlockPos(), station.getItems(), station);
    }

    private StationMenu(final int id, final Inventory inventory, final BlockPos pos, final ItemStackHandler items, @Nullable final StationBlockEntity station) {
        super(StationContent.STATION_MENU.get(), id);
        this.pos = pos;
        this.station = station;
        this.player = inventory.player;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
        addSlot(new SlotItemHandler((IItemHandler) items, StationBlockEntity.FUEL_SLOT, FUEL_X, FUEL_Y));
        addSlot(new SlotItemHandler((IItemHandler) items, StationBlockEntity.UPGRADE_SLOT, UPGRADE_X, UPGRADE_Y));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, INVENTORY_Y + 58));
        }
    }

    @Nullable
    StationBlockEntity getStation() {
        return this.station;
    }

    @Override
    public boolean stillValid(final Player who) {
        return stillValid(this.access, who, StationContent.STATION.get());
    }

    @Override
    public boolean clickMenuButton(final Player who, final int id) {
        if (this.station == null || id < 0 || id >= Action.values().length || who.isSpectator()) {
            return false;
        }
        if (!who.mayBuild()) {
            who.displayClientMessage(Component.translatable("schematica.station.notallowed").withStyle(ChatFormatting.RED), false);
            return false;
        }
        this.station.act(Action.values()[id]);
        this.ticks = 0;
        return true;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (this.station == null || !(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        this.station.countMaterials();
        if (this.ticks % STATUS_INTERVAL == 0) {
            PacketDistributor.sendToPlayer(serverPlayer, this.station.describe(this.containerId));
        }
        if (this.ticks % MATERIALS_INTERVAL == 0) {
            PacketDistributor.sendToPlayer(serverPlayer, this.station.describeMaterials(this.containerId));
        }
        this.ticks++;
    }

    @Override
    public ItemStack quickMoveStack(final Player who, final int index) {
        final Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack = slot.getItem();
        final ItemStack before = stack.copy();
        final int own = 2;
        final int hotbar = own + 27;
        final boolean moved;
        if (index < own) {
            moved = moveItemStackTo(stack, own, this.slots.size(), true);
        } else if (UpgradeItem.levelOf(stack) > 0 && !this.slots.get(1).hasItem()) {
            moved = moveItemStackTo(stack, 1, 2, false);
        } else if (stack.getBurnTime(RecipeType.SMELTING) > 0) {
            moved = moveItemStackTo(stack, 0, 1, false);
        } else {
            moved = index < hotbar ? moveItemStackTo(stack, hotbar, this.slots.size(), false) : moveItemStackTo(stack, own, hotbar, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack);
        slot.onTake(who, stack);
        return before;
    }
}
