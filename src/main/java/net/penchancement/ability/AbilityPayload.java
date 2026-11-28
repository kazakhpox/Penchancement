package net.penchancement.ability;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.penchancement.Penchancement;

/** Client to server: the player used an ability ({@link Ability}). */
public record AbilityPayload(Ability ability) implements CustomPacketPayload {
    public static final Type<AbilityPayload> TYPE = new Type<>(Penchancement.id("ability"));
    public static final StreamCodec<ByteBuf, AbilityPayload> CODEC = ByteBufCodecs.VAR_INT
            .map(i -> new AbilityPayload(Ability.values()[Math.floorMod(i, Ability.values().length)]), p -> p.ability().ordinal());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
