package com.iafenvoy.iceandfire.item;

import com.iafenvoy.iceandfire.config.IafCommonConfig;
import com.iafenvoy.iceandfire.entity.EntityDragonBase;
import com.iafenvoy.iceandfire.registry.IafItems;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ItemDragonSeeker extends Item {
    private final SeekerType type;

    public ItemDragonSeeker(SeekerType type) {
        super(properties(type));
        this.type = type;
    }

    private static Settings properties(SeekerType type) {
        Settings properties = new Settings().maxCount(1).rarity(type.rarity);
        if (type == SeekerType.GODLY) return properties;
        properties.maxDamage(type.durability);
        return properties;
    }

    @Override
    public boolean canRepair(ItemStack stack, ItemStack ingredient) {
        if (type != SeekerType.LEGENDARY) return ingredient.isOf(Items.NETHERITE_INGOT);
        return ingredient.isOf(IafItems.DRAGONSTEEL_FIRE_INGOT.get()) || ingredient.isOf(IafItems.DRAGONSTEEL_ICE_INGOT.get())
                || ingredient.isOf(IafItems.DRAGONSTEEL_LIGHTNING_INGOT.get());
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (world.isClient) return TypedActionResult.fail(user.getStackInHand(hand));
        if (!IafCommonConfig.INSTANCE.misc.enableDragonSeeker.getValue()) {
            user.sendMessage(Text.translatable("text.iceandfire.not_enable"), false);
            return super.use(world, user, hand);
        }
        ItemStack stack = user.getStackInHand(hand);
        if (type != SeekerType.GODLY) stack.damage(1, user, player -> player.sendToolBreakStatus(hand));
        IafCommonConfig.SeekerConfig config = type.config();
        double x = user.getX(), y = user.getY(), z = user.getZ();
        // Dragonseeker scans loaded entities in a fixed box, independently of the signal falloff.
        Box area = new Box(x - 300, -64, z - 300, x + 300, y + 100, z + 300);
        EntityDragonBase nearest = null;
        float distance = Float.MAX_VALUE;
        for (EntityDragonBase dragon : world.getEntitiesByClass(EntityDragonBase.class, area, entity -> true)) {
            if (!config.detectsCorpses.getValue() && dragon.isModelDead()) continue;
            if (!config.detectsTame.getValue() && dragon.isTamed()) continue;
            float current = dragon.distanceTo(user);
            if (current < distance) {
                nearest = dragon;
                distance = current;
            }
        }
        if (type == SeekerType.GODLY) {
            user.sendMessage(nearest == null ? Text.translatable("item.iceandfire.dragon_seeker.not_found")
                    : Text.literal(Math.round(distance) + ", x=" + (int) nearest.getX() + ", y=" + (int) nearest.getY() + ", z=" + (int) nearest.getZ()));
        }
        boolean ping = world.getRandom().nextDouble() <= config.pingChance(distance);
        SoundEvent sound = ping ? type.pingSound() : SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
        float volume = ping ? config.pingVolume(distance) : config.minVol.getValue().floatValue();
        float pitch = (ping ? config.maxPitch : config.minPitch).getValue().floatValue();
        world.playSound(null, x, y, z, sound, SoundCategory.MASTER, volume, pitch);
        return TypedActionResult.consume(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        super.appendTooltip(stack, world, tooltip, context);
        String name = Registries.ITEM.getId(this).getPath();
        tooltip.add(Text.translatable("item.iceandfire." + name + ".tooltip"));
        tooltip.add(Text.translatable("item.iceandfire.dragon_seeker.credit").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withItalic(true)));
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
                case NORMAL -> SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
                case EPIC -> SoundEvents.BLOCK_NOTE_BLOCK_HARP.value();
                case LEGENDARY, GODLY -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            };
        }
    }
}
