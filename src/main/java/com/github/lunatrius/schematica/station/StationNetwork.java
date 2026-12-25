package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;
import java.util.function.Consumer;

/** Packets of the station. Optional, so that a player with the mod can still join a server without it. */
public final class StationNetwork {
    /** Leaves room for the rest of the packet, which may have 32767 bytes. */
    public static final int PART_SIZE = 30000;
    private static final int MAX_NAME = 128;

    /** Set by the client. */
    public static Consumer<Status> statusHandler = status -> {};
    public static Consumer<Materials> materialsHandler = materials -> {};
    public static Consumer<Frame> frameHandler = frame -> {};

    private StationNetwork() {}

    /** Announces a print for the station whose menu is open. */
    public record UploadStart(int containerId, BlockPos origin, String name, int bytes) implements CustomPacketPayload {
        public static final Type<UploadStart> TYPE = payloadType("print_upload");
        static final StreamCodec<ByteBuf, UploadStart> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, UploadStart::containerId,
                BlockPos.STREAM_CODEC, UploadStart::origin, ByteBufCodecs.stringUtf8(MAX_NAME), UploadStart::name,
                ByteBufCodecs.VAR_INT, UploadStart::bytes, UploadStart::new);

        public UploadStart {
            name = name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
        }

        @Override
        public Type<UploadStart> type() {
            return TYPE;
        }
    }

    /** The next bytes of it. */
    public record UploadPart(byte[] bytes) implements CustomPacketPayload {
        public static final Type<UploadPart> TYPE = payloadType("print_part");
        static final StreamCodec<ByteBuf, UploadPart> CODEC = ByteBufCodecs.byteArray(PART_SIZE).map(UploadPart::new, UploadPart::bytes);

        @Override
        public Type<UploadPart> type() {
            return TYPE;
        }
    }

    /**
     * What the menu shows.
     *
     * @param pos what it waits for, or the other station
     * @param item what is missing
     */
    public record Status(int containerId, StationStatus status, String name, BlockPos pos, Item item, int done, int total, int skipped, int blocksOfHeat,
            int speed, int cables, int chests, int heatSources, ReplaceMode mode, boolean protect, boolean skipping, boolean freeFuel,
            Drive.State drive, boolean powered) implements CustomPacketPayload {
        public static final Type<Status> TYPE = payloadType("station_status");
        private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of((buffer, status) -> {
            buffer.writeVarInt(status.containerId);
            buffer.writeEnum(status.status);
            buffer.writeUtf(status.name);
            buffer.writeBlockPos(status.pos);
            ITEM.encode(buffer, status.item);
            for (final int number : new int[] { status.done, status.total, status.skipped, status.blocksOfHeat, status.speed, status.cables, status.chests, status.heatSources }) {
                buffer.writeVarInt(number);
            }
            buffer.writeEnum(status.mode);
            buffer.writeBoolean(status.protect);
            buffer.writeBoolean(status.skipping);
            buffer.writeBoolean(status.freeFuel);
            buffer.writeEnum(status.drive);
            buffer.writeBoolean(status.powered);
        }, buffer -> new Status(buffer.readVarInt(), buffer.readEnum(StationStatus.class), buffer.readUtf(), buffer.readBlockPos(), ITEM.decode(buffer),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readEnum(ReplaceMode.class), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readEnum(Drive.State.class), buffer.readBoolean()));

        @Override
        public Type<Status> type() {
            return TYPE;
        }
    }

    /** One line of the list beside the menu: what the print still needs, and what the chests have. */
    public record Material(Item item, int needed, int available) {
        static final StreamCodec<RegistryFriendlyByteBuf, Material> CODEC = StreamCodec.composite(ByteBufCodecs.registry(Registries.ITEM), Material::item,
                ByteBufCodecs.VAR_INT, Material::needed, ByteBufCodecs.VAR_INT, Material::available, Material::new);
    }

    /** Without a print, only what the chests have. */
    public record Materials(int containerId, List<Material> list) implements CustomPacketPayload {
        public static final Type<Materials> TYPE = payloadType("station_materials");
        static final StreamCodec<RegistryFriendlyByteBuf, Materials> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Materials::containerId,
                Material.CODEC.apply(ByteBufCodecs.list()), Materials::list, Materials::new);

        @Override
        public Type<Materials> type() {
            return TYPE;
        }
    }

    /**
     * Where the print head goes next, for everybody near the building.
     *
     * @param ticks how long it takes, or a negative number when the print is over
     */
    public record Frame(BlockPos station, BlockPos origin, Vec3i size, Skin skin, BlockPos head, int ticks) implements CustomPacketPayload {
        public static final Type<Frame> TYPE = payloadType("print_frame");
        static final StreamCodec<RegistryFriendlyByteBuf, Frame> CODEC = StreamCodec.of((buffer, frame) -> {
            buffer.writeBlockPos(frame.station);
            buffer.writeBlockPos(frame.origin);
            buffer.writeVarInt(frame.size.getX());
            buffer.writeVarInt(frame.size.getY());
            buffer.writeVarInt(frame.size.getZ());
            buffer.writeEnum(frame.skin);
            buffer.writeBlockPos(frame.head);
            buffer.writeVarInt(frame.ticks);
        }, buffer -> new Frame(buffer.readBlockPos(), buffer.readBlockPos(), new Vec3i(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()),
                buffer.readEnum(Skin.class), buffer.readBlockPos(), buffer.readVarInt()));

        @Override
        public Type<Frame> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(final String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, name));
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        event.registrar("4").optional()
                .playToServer(UploadStart.TYPE, UploadStart.CODEC, (payload, context) -> Uploads.start((ServerPlayer) context.player(), payload))
                .playToServer(UploadPart.TYPE, UploadPart.CODEC, (payload, context) -> Uploads.add((ServerPlayer) context.player(), payload.bytes()))
                .playToClient(Status.TYPE, Status.CODEC, (payload, context) -> statusHandler.accept(payload))
                .playToClient(Materials.TYPE, Materials.CODEC, (payload, context) -> materialsHandler.accept(payload))
                .playToClient(Frame.TYPE, Frame.CODEC, (payload, context) -> frameHandler.accept(payload));
    }
}
