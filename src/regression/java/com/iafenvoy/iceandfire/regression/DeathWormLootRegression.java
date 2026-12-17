package com.iafenvoy.iceandfire.regression;

import com.iafenvoy.iceandfire.IceAndFire;
import com.iafenvoy.iceandfire.entity.DeathWormEntity;
import com.iafenvoy.iceandfire.registry.IafEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Opt-in tests use real loot tables, contexts and native item-drop capture. */
public final class DeathWormLootRegression {
    private static final String TYPE_DEFAULT_TABLE = "iceandfire:entities/deathworm";

    private record Variant(int color, float scale, String tableName) {
        ResourceKey<LootTable> expectedTable() {
            return ResourceKey.create(Registries.LOOT_TABLE, IceAndFire.id("entities/" + this.tableName));
        }
    }

    private static final List<Variant> VARIANTS = List.of(
            new Variant(0, 0.5F, "deathworm_tan"),
            new Variant(0, 4.0F, "deathworm_tan_giant"),
            new Variant(1, 0.5F, "deathworm_red"),
            new Variant(1, 4.0F, "deathworm_red_giant"),
            new Variant(2, 0.5F, "deathworm_white"),
            new Variant(2, 4.0F, "deathworm_white_giant")
    );

    private static final class Probe extends DeathWormEntity {
        private long seed = 1;

        Probe(ServerLevel level, int color, float scale) {
            super(IafEntities.DEATH_WORM.get(), level);
            setAge(0);
            setWormAge(5);
            setDeathWormScale(scale);
            setVariant(color);
            setPos(0, 150, 0);
        }

        @Override
        public long getLootTableSeed() {
            return this.seed;
        }

        List<ItemStack> emit(ServerLevel level, DamageSource source) {
            List<ItemEntity> captured = new ArrayList<>();
            captureDrops(captured);
            try {
                dropFromLootTable(level, source, true);
                return captured.stream().map(ItemEntity::getItem).toList();
            } finally {
                captureDrops(null);
                discard();
            }
        }

        void custom(ServerLevel level, String id) {
            CompoundTag data = new CompoundTag();
            data.putString("DeathLootTable", id);
            data.putInt("Variant", getVariant());
            data.putInt("WormAge", getWormAge());
            data.putFloat("Scale", getDeathwormScale());
            readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        }
    }

    private static Map<String, Integer> count(List<ItemStack> stacks) {
        Map<String, Integer> result = new TreeMap<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                result.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
            }
        }
        return result;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void run(ServerLevel level) {
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000001337"), "WormLootQA"));
        ItemStack previous = player.getMainHandItem().copy();
        try {
            for (int looting : new int[]{0, 3}) {
                ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                if (looting > 0) {
                    sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), looting);
                }
                player.setItemSlot(EquipmentSlot.MAINHAND, sword);
                DamageSource source = level.damageSources().playerAttack(player);
                for (Variant variant : VARIANTS) {
                    Probe worm = new Probe(level, variant.color(), variant.scale());
                    worm.setLastHurtByPlayer(player, 100);
                    ResourceKey<LootTable> expectedTable = variant.expectedTable();
                    Map<String, Integer> expected = null;
                    for (int seed = 1; seed <= 512; seed++) {
                        worm.seed = seed;
                        List<ItemStack> reference = new ArrayList<>();
                        worm.dropFromLootTable(level, source, true, expectedTable, reference::add);
                        Map<String, Integer> roll = count(reference);
                        if (roll.keySet().stream().anyMatch(key -> key.contains("chitin"))
                                && roll.keySet().stream().anyMatch(key -> key.contains("egg"))) {
                            expected = roll;
                            break;
                        }
                    }
                    require(expected != null, "No positive reference roll for " + variant.tableName());
                    require(count(worm.emit(level, source)).equals(expected),
                            "Wrong drops for " + variant.tableName() + " with Looting " + looting);
                }
            }
            DamageSource source = level.damageSources().genericKill();
            require(customDrops(level, source, "minecraft:entities/pig").containsKey("minecraft:porkchop"),
                    "Custom pig loot table was replaced");
            require(customDrops(level, source, "minecraft:empty").isEmpty(), "Custom empty loot table was replaced");
            Map<String, Integer> defaultDrops = Map.of("minecraft:apple", 1);
            require(customDrops(level, source, TYPE_DEFAULT_TABLE).equals(defaultDrops),
                    "Explicit loot table using the type default key was replaced");
            require(count(new Probe(level, 99, 0.5F).emit(level, source)).equals(defaultDrops),
                    "Invalid variant did not fall back to the type default table");
        } finally {
            player.setItemSlot(EquipmentSlot.MAINHAND, previous);
        }
    }

    private static Map<String, Integer> customDrops(ServerLevel level, DamageSource source, String table) {
        Probe worm = new Probe(level, 0, 0.5F);
        worm.custom(level, table);
        return count(worm.emit(level, source));
    }
}
