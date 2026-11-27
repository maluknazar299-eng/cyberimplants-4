package com.friends.cyberimplants;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class ImplantItem extends Item {
    private final Implant implant;

    public ImplantItem(Implant implant, Item.Properties properties) {
        super(properties);
        this.implant = implant;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        if (player.getTags().contains(implant.tag)) {
            player.displayClientMessage(Component.translatable("message.cyberimplants.already"), true);
            return InteractionResult.FAIL;
        }

        player.addTag(implant.tag);

        if (level instanceof ServerLevel serverLevel) {
            // "операція" трохи болить, але не вбиває
            if (player.getHealth() > 4.0f) {
                player.hurtServer(serverLevel, serverLevel.damageSources().generic(), 2.0f);
            }
            serverLevel.playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE,
                    SoundSource.PLAYERS, 0.7f, 1.6f);
        }

        player.displayClientMessage(Component.translatable("message.cyberimplants.installed",
                Component.translatable("item.cyberimplants." + implant.id)), true);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return InteractionResult.SUCCESS;
    }
}
