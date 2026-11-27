package com.friends.cyberimplants;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Пакет клієнт -> сервер: гравець натиснув клавішу Сандевістану. */
public record SandevistanPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SandevistanPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CyberImplantsMod.MOD_ID, "sandevistan"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SandevistanPayload> CODEC =
            StreamCodec.unit(new SandevistanPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
