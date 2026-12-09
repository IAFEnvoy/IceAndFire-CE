package com.iafenvoy.iceandfire.regression;

import com.iafenvoy.iceandfire.entity.DeathWormEntity;
import com.iafenvoy.iceandfire.registry.IafEntities;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Opt-in tests use real loot tables, contexts and native item-drop capture. */
public final class DeathWormLootRegression {
    private static final class Probe extends DeathWormEntity {
        long seed=1;
        Probe(ServerLevel level,int color,float scale){
            super(IafEntities.DEATH_WORM.get(),level);
            setAge(0);setWormAge(5);setDeathWormScale(scale);setVariant(color);setPos(0,150,0);
        }
        @Override public long getLootTableSeed(){return seed;}
        ResourceKey<LootTable> variantTable(){return getDefaultLootTable();}
        List<ItemStack> emit(ServerLevel level,DamageSource source){
            Collection<ItemEntity> captured=new ArrayList<>();captureDrops(captured);
            try{dropFromLootTable(level,source,true);return captured.stream().map(ItemEntity::getItem).toList();}
            finally{captureDrops(null);discard();}
        }
        void custom(ServerLevel level,String id){
            CompoundTag data=new CompoundTag();data.putString("DeathLootTable",id);
            data.putInt("Variant",getVariant());data.putInt("WormAge",getWormAge());data.putFloat("Scale",getDeathwormScale());
            readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        }
    }
    private static Map<String,Integer> count(List<ItemStack> stacks){
        Map<String,Integer> result=new TreeMap<>();
        for(ItemStack stack:stacks)if(!stack.isEmpty())result.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),stack.getCount(),Integer::sum);
        return result;
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static int run(ServerLevel level){
        int checks=0;
        var player=FakePlayerFactory.get(level,new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000001337"),"WormLootQA"));
        ItemStack previous=player.getMainHandItem().copy();
        try{
            for(int looting:new int[]{0,3}){
                ItemStack sword=new ItemStack(Items.DIAMOND_SWORD);
                if(looting>0)sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING),looting);
                player.setItemSlot(EquipmentSlot.MAINHAND,sword);
                for(int color=0;color<3;color++)for(float scale:new float[]{0.5F,4F}){
                    Probe worm=new Probe(level,color,scale);worm.setLastHurtByPlayer(player,100);
                    DamageSource source=level.damageSources().playerAttack(player);Map<String,Integer> expected=null;
                    for(int seed=1;seed<=512;seed++){
                        worm.seed=seed;List<ItemStack> reference=new ArrayList<>();
                        worm.dropFromLootTable(level,source,true,worm.variantTable(),reference::add);
                        Map<String,Integer> roll=count(reference);
                        if(roll.keySet().stream().anyMatch(k->k.contains("chitin"))&&roll.keySet().stream().anyMatch(k->k.contains("egg"))){expected=roll;break;}
                    }
                    require(expected!=null,"No positive reference roll for color="+color+", scale="+scale);checks++;
                    require(count(worm.emit(level,source)).equals(expected),"Variant drops changed for color="+color+", scale="+scale+", Looting="+looting);checks++;
                }
            }
            for(String table:List.of("minecraft:entities/pig","minecraft:empty")){
                Probe worm=new Probe(level,0,0.5F);worm.custom(level,table);
                Map<String,Integer> result=count(worm.emit(level,level.damageSources().genericKill()));
                require(table.endsWith("pig")?result.containsKey("minecraft:porkchop"):result.isEmpty(),"Custom loot override was replaced: "+table);checks++;
            }
            require(new Probe(level,99,0.5F).emit(level,level.damageSources().genericKill()).isEmpty(),"Invalid variant must fall back safely");checks++;
            return checks;
        }finally{player.setItemSlot(EquipmentSlot.MAINHAND,previous);}
    }
}
