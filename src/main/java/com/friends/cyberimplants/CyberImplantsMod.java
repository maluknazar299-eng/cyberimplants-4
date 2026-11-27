package com.friends.cyberimplants;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CyberImplantsMod implements ModInitializer {
    public static final String MOD_ID = "cyberimplants";
    public static final Map<Implant, Item> ITEMS = new EnumMap<>(Implant.class);

    // Сандевістан: тривалість, перезарядка (тіки), радіус «завмирання» світу
    private static final int SAND_DURATION = 200;   // 10 c
    private static final int SAND_COOLDOWN = 800;   // 40 c від активації
    private static final double SAND_RADIUS = 24.0;

    private static int serverTick = 0;
    private static final Map<UUID, Integer> sandActiveUntil = new HashMap<>();
    private static final Map<UUID, Integer> sandReadyAt = new HashMap<>();

    @Override
    public void onInitialize() {
        // --- предмети ---
        for (Implant i : Implant.values()) {
            Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, i.id);
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
            ItemLore lore = new ItemLore(List.of(
                    Component.translatable("item.cyberimplants." + i.id + ".desc").withStyle(ChatFormatting.AQUA),
                    Component.translatable("tooltip.cyberimplants.install").withStyle(ChatFormatting.DARK_GRAY)));
            Item.Properties props = new Item.Properties()
                    .setId(key)
                    .stacksTo(1)
                    .component(DataComponents.LORE, lore);
            Item item = new ImplantItem(i, props);
            Registry.register(BuiltInRegistries.ITEM, key, item);
            ITEMS.put(i, item);
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> ITEMS.values().forEach(entries::accept));

        // --- мережа: клавіша V ---
        PayloadTypeRegistry.playC2S().register(SandevistanPayload.TYPE, SandevistanPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SandevistanPayload.TYPE,
                (payload, context) -> activateSandevistan(context.player()));

        // Імпланти переживають смерть
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            for (Implant i : Implant.values())
                if (oldPlayer.getTags().contains(i.tag)) newPlayer.addTag(i.tag);
        });

        // Сухожилля глушать падіння
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer p && has(p, Implant.TENDONS) && source.is(DamageTypes.FALL)));

        // Клинки Богомола та Руки Горили (бій порожньою рукою)
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide() || !(entity instanceof LivingEntity target)) return InteractionResult.PASS;
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;

            if (player.getTags().contains(Implant.MANTIS.tag)) {
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
                level.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.6f, 1.8f);
            }
            if (player.getTags().contains(Implant.GORILLA.tag)) {
                target.knockback(1.6, player.getX() - target.getX(), player.getZ() - target.getZ());
                level.playSound(null, target.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 0.8f, 1.0f);
            }
            return InteractionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            serverTick = server.getTickCount();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                tickSandevistan(p, serverTick);
                if (serverTick % 10 == 0) applyEffects(p, serverTick);
            }
        });

        // /implants — список твоїх імплантів
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("implants").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                int n = 0;
                for (Implant i : Implant.values()) {
                    if (has(p, i)) {
                        n++;
                        p.sendSystemMessage(Component.literal("• ")
                                .append(Component.translatable("item." + MOD_ID + "." + i.id)));
                    }
                }
                if (n == 0) p.sendSystemMessage(Component.translatable("message.cyberimplants.none"));
                return n;
            })));
    }

    private static boolean has(ServerPlayer p, Implant i) {
        return p.getTags().contains(i.tag);
    }

    private static void effect(ServerPlayer p, Holder<MobEffect> e, int amp, int dur) {
        p.addEffect(new MobEffectInstance(e, dur, amp, true, false, true));
    }

    // ---------- Сандевістан ----------
    private static void activateSandevistan(ServerPlayer p) {
        if (!has(p, Implant.SANDEVISTAN)) {
            p.displayClientMessage(Component.translatable("message.cyberimplants.no_sandevistan"), true);
            return;
        }
        int now = serverTick;
        UUID id = p.getUUID();
        if (sandActiveUntil.getOrDefault(id, 0) > now) return; // вже працює
        int ready = sandReadyAt.getOrDefault(id, 0);
        if (ready > now) {
            p.displayClientMessage(Component.translatable("message.cyberimplants.sand_cooldown", (ready - now) / 20 + 1), true);
            return;
        }
        sandActiveUntil.put(id, now + SAND_DURATION);
        sandReadyAt.put(id, now + SAND_COOLDOWN);
        ServerLevel w = (ServerLevel) p.level();
        w.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 0.5f);
        p.displayClientMessage(Component.translatable("message.cyberimplants.sand_on"), true);
    }

    private static void tickSandevistan(ServerPlayer p, int now) {
        UUID id = p.getUUID();
        Integer until = sandActiveUntil.get(id);
        if (until == null) return;

        ServerLevel w = (ServerLevel) p.level();
        if (now >= until || !has(p, Implant.SANDEVISTAN)) {
            sandActiveUntil.remove(id);
            // Перегрів
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0));
            w.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0f, 0.6f);
            p.displayClientMessage(Component.translatable("message.cyberimplants.sand_off"), true);
            return;
        }

        // Шлейф
        w.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.25, 0.5, 0.25, 0.01);
        w.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.3, p.getZ(), 2, 0.2, 0.1, 0.2, 0.0);

        if (now % 5 == 0) {
            effect(p, MobEffects.SPEED, 4, 30);
            effect(p, MobEffects.HASTE, 2, 30);
            effect(p, MobEffects.STRENGTH, 1, 30);
            effect(p, MobEffects.JUMP_BOOST, 1, 30);
            // Світ «завмирає»
            AABB box = p.getBoundingBox().inflate(SAND_RADIUS);
            for (LivingEntity e : w.getEntitiesOfClass(LivingEntity.class, box, e -> e != p)) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 5, true, false));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 15, 3, true, false));
            }
        }
    }

    // ---------- Пасивні ефекти ----------
    private static void applyEffects(ServerPlayer p, int ticks) {
        int count = 0;
        for (Implant i : Implant.values()) if (has(p, i)) count++;
        if (count == 0) return;

        if (has(p, Implant.EYE)) effect(p, MobEffects.NIGHT_VISION, 0, 260);
        if (has(p, Implant.LEGS)) {
            effect(p, MobEffects.SPEED, 1, 40);
            effect(p, MobEffects.JUMP_BOOST, 1, 40);
        }
        if (has(p, Implant.ARM)) {
            effect(p, MobEffects.STRENGTH, 1, 40);
            effect(p, MobEffects.HASTE, 1, 40);
        }
        if (has(p, Implant.HEART)) {
            effect(p, MobEffects.HEALTH_BOOST, 1, 40);
            effect(p, MobEffects.RESISTANCE, 0, 40);
        }
        if (has(p, Implant.MANTIS) && p.getMainHandItem().isEmpty())
            effect(p, MobEffects.STRENGTH, 2, 40);
        if (has(p, Implant.GORILLA)) {
            effect(p, MobEffects.STRENGTH, 0, 40);
            effect(p, MobEffects.HASTE, 2, 40);
        }
        if (has(p, Implant.ARMOR)) effect(p, MobEffects.RESISTANCE, 1, 40);
        if (has(p, Implant.CAMO) && p.isShiftKeyDown()) effect(p, MobEffects.INVISIBILITY, 0, 40);
        if (has(p, Implant.TENDONS)) effect(p, MobEffects.JUMP_BOOST, 2, 40);
        if (has(p, Implant.LUNGS)) {
            effect(p, MobEffects.WATER_BREATHING, 0, 260);
            effect(p, MobEffects.DOLPHINS_GRACE, 0, 40);
        }
        if (has(p, Implant.THERMAL)) effect(p, MobEffects.FIRE_RESISTANCE, 0, 260);
        if (has(p, Implant.NEURAL)) effect(p, MobEffects.LUCK, 1, 260);
        if (has(p, Implant.BLOOD_PUMP) && p.getHealth() <= 6.0f)
            effect(p, MobEffects.REGENERATION, 2, 40);

        // Кіберпсихоз: забагато заліза в тілі
        if (count >= 7 && ticks % 600 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0));
            if (count >= 10) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
            p.displayClientMessage(Component.translatable("message.cyberimplants.psychosis"), true);
        }
    }
}
