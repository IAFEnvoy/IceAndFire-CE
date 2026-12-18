package com.iafenvoy.iceandfire.item;

import com.iafenvoy.iceandfire.config.IafCommonConfig;
import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.iceandfire.registry.IafItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class DragonSeekerItem extends Item {
    private final SeekerType type;

    public DragonSeekerItem(SeekerType type) {
        super(properties(type));
        this.type = type;
    }

    private static Properties properties(SeekerType type) {
        Properties properties = new Properties().stacksTo(1).rarity(type.rarity);
        if (type == SeekerType.GODLY) return properties;
        properties.durability(type.durability);
        return properties;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack ingredient) {
        if (type != SeekerType.LEGENDARY) return ingredient.is(Items.NETHERITE_INGOT);
        return ingredient.is(IafItems.DRAGONSTEEL_FIRE_INGOT.get()) || ingredient.is(IafItems.DRAGONSTEEL_ICE_INGOT.get())
                || ingredient.is(IafItems.DRAGONSTEEL_LIGHTNING_INGOT.get());
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, @NotNull InteractionHand hand) {
        if (world.isClientSide) return InteractionResultHolder.fail(user.getItemInHand(hand));
        if (!IafCommonConfig.INSTANCE.misc.enableDragonSeeker.getValue()) {
            user.displayClientMessage(Component.translatable("text.iceandfire.not_enable"), false);
            return super.use(world, user, hand);
        }
        ItemStack stack = user.getItemInHand(hand);
        if (type != SeekerType.GODLY) stack.hurtAndBreak(1, user, LivingEntity.getSlotForHand(hand));
        IafCommonConfig.SeekerConfig config = type.config();
        double x = user.getX(), y = user.getY(), z = user.getZ();
        // Dragonseeker scans loaded entities in a fixed box, independently of the signal falloff.
        AABB area = new AABB(x - 300, -64, z - 300, x + 300, y + 100, z + 300);
        DragonBaseEntity nearest = null;
        float distance = Float.MAX_VALUE;
        for (DragonBaseEntity dragon : world.getEntitiesOfClass(DragonBaseEntity.class, area)) {
            if (!config.detectsCorpses.getValue() && dragon.isModelDead()) continue;
            if (!config.detectsTame.getValue() && dragon.isTame()) continue;
            float current = dragon.distanceTo(user);
            if (current < distance) {
                nearest = dragon;
                distance = current;
            }
        }
        if (type == SeekerType.GODLY) {
            user.sendSystemMessage(nearest == null ? Component.translatable("item.iceandfire.dragon_seeker.not_found")
                    : Component.literal(Math.round(distance) + ", x=" + (int) nearest.getX() + ", y=" + (int) nearest.getY() + ", z=" + (int) nearest.getZ()));
        }
        boolean ping = world.getRandom().nextDouble() <= config.pingChance(distance);
        SoundEvent sound = ping ? type.pingSound() : SoundEvents.NOTE_BLOCK_BASS.value();
        float volume = ping ? config.pingVolume(distance) : config.minVol.getValue().floatValue();
        float pitch = (ping ? config.maxPitch : config.minPitch).getValue().floatValue();
        world.playSound(null, x, y, z, sound, SoundSource.MASTER, volume, pitch);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context, @NotNull List<Component> tooltip, @NotNull TooltipFlag type) {
        super.appendHoverText(stack, context, tooltip, type);
        String name = BuiltInRegistries.ITEM.getKey(this).getPath();
        tooltip.add(Component.translatable("item.iceandfire." + name + ".tooltip"));
        tooltip.add(Component.translatable("item.iceandfire.dragon_seeker.credit").setStyle(Style.EMPTY.withColor(ChatFormatting.GRAY).withItalic(true)));
    }

    public enum SeekerType {
        NORMAL(128, Rarity.UNCOMMON),
        EPIC(256, Rarity.RARE),
        LEGENDARY(512, Rarity.RARE),
        GODLY(0, Rarity.EPIC);

        private final int durability;
        private final Rarity rarity;

        SeekerType(int durability, Rarity rarity) {
            this.durability = durability;
            this.rarity = rarity;
        }

        private IafCommonConfig.SeekerConfig config() {
            IafCommonConfig config = IafCommonConfig.INSTANCE;
            return switch (this) {
                case NORMAL -> config.basicSeeker;
                case EPIC -> config.epicSeeker;
                case LEGENDARY -> config.legendarySeeker;
                case GODLY -> config.mythicSeeker;
            };
        }

        private SoundEvent pingSound() {
            return switch (this) {
                case NORMAL -> SoundEvents.NOTE_BLOCK_BASS.value();
                case EPIC -> SoundEvents.NOTE_BLOCK_HARP.value();
                case LEGENDARY, GODLY -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            };
        }
    }
}
