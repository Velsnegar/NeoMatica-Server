package com.github.lunatrius.schematica.supply;

import com.github.lunatrius.schematica.Schematica;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Packets for supply chests. Optional, so that both sides can still play with someone who lacks the mod. */
public final class SupplyNetwork {
    private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);
    /** The same as for /tp. */
    public static final int TELEPORT_PERMISSION = 2;
    /** Set by the client. */
    public static Consumer<Status> statusHandler = status -> {};

    private SupplyNetwork() {}

    /** Asks for a {@link Status}. */
    public record Query() implements CustomPacketPayload {
        public static final Type<Query> TYPE = payloadType("supply_query");
        static final StreamCodec<ByteBuf, Query> CODEC = StreamCodec.unit(new Query());

        @Override
        public Type<Query> type() {
            return TYPE;
        }
    }

    /** Asks to be teleported to one of these chests. */
    public record Teleport(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Teleport> TYPE = payloadType("supply_teleport");
        static final StreamCodec<ByteBuf, Teleport> CODEC = BlockPos.STREAM_CODEC.map(Teleport::new, Teleport::pos);

        @Override
        public Type<Teleport> type() {
            return TYPE;
        }
    }

    /** The chests on the cables of the player's stations in this dimension, and what they contain. */
    public record Status(List<BlockPos> chests, Map<Item, Integer> items) implements CustomPacketPayload {
        public static final Type<Status> TYPE = payloadType("supply_status");
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), Status::chests,
                ByteBufCodecs.map(HashMap::new, ITEM, ByteBufCodecs.VAR_INT), Status::items, Status::new);

        @Override
        public Type<Status> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(final String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, name));
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        event.registrar("2").optional()
                .playToServer(Query.TYPE, Query.CODEC, (payload, context) -> SupplyChests.query((ServerPlayer) context.player()))
                .playToServer(Teleport.TYPE, Teleport.CODEC, (payload, context) -> SupplyChests.teleport((ServerPlayer) context.player(), payload.pos()))
                .playToClient(Status.TYPE, Status.CODEC, (payload, context) -> statusHandler.accept(payload));
    }
}
