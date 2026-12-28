package com.iafenvoy.iceandfire.regression;

import com.iafenvoy.iceandfire.entity.*;
import com.iafenvoy.iceandfire.entity.pathfinding.DeathWormNodeMaker;
import com.iafenvoy.iceandfire.entity.util.StymphalianBirdFlock;
import com.iafenvoy.iceandfire.item.block.DragonForgeCoreBlock;
import com.iafenvoy.iceandfire.item.block.ReturningStateBlock;
import com.iafenvoy.iceandfire.item.block.entity.*;
import com.iafenvoy.iceandfire.recipe.DragonForgeRecipe;
import com.iafenvoy.iceandfire.registry.*;
import com.iafenvoy.iceandfire.screen.menu.LecternMenu;
import com.iafenvoy.iceandfire.util.SearchCooldown;
import com.iafenvoy.iceandfire.world.DragonPosWorldData;
import com.iafenvoy.iceandfire.world.DragonSummoning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.TagValueInput;

@net.neoforged.fml.common.EventBusSubscriber
public final class IssueRegressionTests {
    private static java.util.List<java.lang.reflect.Method> tests() {
        return java.util.Arrays.stream(IssueRegressionTests.class.getDeclaredMethods())
                .filter(method -> java.lang.reflect.Modifier.isPublic(method.getModifiers())
                        && method.getParameterCount() == 1 && method.getParameterTypes()[0] == GameTestHelper.class)
                .sorted(java.util.Comparator.comparing(java.lang.reflect.Method::getName)).toList();
    }

    private static net.minecraft.resources.Identifier id(java.lang.reflect.Method method) {
        return com.iafenvoy.iceandfire.IceAndFire.id(method.getName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT));
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void registerFunctions(net.neoforged.neoforge.registries.RegisterEvent event) {
        event.register(net.minecraft.core.registries.Registries.TEST_FUNCTION, registry -> {
            for (var method : tests()) registry.register(id(method), helper -> {
                try { method.invoke(null, helper); }
                catch (java.lang.reflect.InvocationTargetException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new RuntimeException(cause);
                } catch (ReflectiveOperationException exception) { throw new RuntimeException(exception); }
            });
        });
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void registerTests(net.neoforged.neoforge.event.RegisterGameTestsEvent event) {
        for (var method : tests()) {
            var environment = event.registerEnvironment(id(method));
            var data = new net.minecraft.gametest.framework.TestData<>(environment,
                    com.iafenvoy.iceandfire.IceAndFire.id("regression_empty"), 600, 2, true);
            event.registerTest(id(method), new net.minecraft.gametest.framework.FunctionGameTestInstance(
                    net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TEST_FUNCTION, id(method)), data));
        }
    }

    // GameTestServer deliberately skips wall-clock tick waits. Pace I/O tests at normal
    // server speed so their production 200-tick deadline is also ten real seconds.
    @net.neoforged.bus.api.SubscribeEvent
    public static void paceChunkIoTests(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre event) {
        if (event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)
            java.util.concurrent.locks.LockSupport.parkNanos(50_000_000L);
    }

    private static final BlockPos POS = new BlockPos(3, 2, 3);

    public static void wanderingDragonLeavesRoostBlocksIntact(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        helper.setBlock(POS, Blocks.STONE);
        dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(0);
        helper.setBlock(POS.north(2), Blocks.STONE);
        dragon.move(MoverType.SELF, Vec3.ZERO);
        dragon.move(MoverType.SELF, new Vec3(0.75, 0, 0));
        helper.assertTrue(dragon.horizontalCollision, "The wandering dragon must reach the obstacle");
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.STONE), "Unexpected block at " + POS);
        helper.assertTrue(helper.getBlockState(POS.north(2)).is(Blocks.STONE), "Unexpected block at " + POS.north(2));
        dragon.discard();
        helper.succeed();
    }

    public static void pursuingDragonBreaksOnlyTheBlockInItsWay(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var target = helper.spawnWithNoFreeWill(EntityType.PIG, POS.east(2));
        dragon.setTarget(target);
        helper.setBlock(POS, Blocks.STONE);
        dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(0);
        helper.setBlock(POS.north(2), Blocks.STONE);
        dragon.move(MoverType.SELF, new Vec3(0, 0, 0.25));
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.STONE), "Unexpected block at " + POS);
        dragon.move(MoverType.SELF, new Vec3(0.75, 0, 0));
        helper.assertTrue(dragon.horizontalCollision, "The chasing dragon must reach the obstacle");
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.AIR), "Unexpected block at " + POS);
        helper.assertTrue(helper.getBlockState(POS.north(2)).is(Blocks.STONE), "Unexpected block at " + POS.north(2));
        target.discard();
        dragon.discard();
        helper.succeed();
    }

    public static void riddenDragonLandsOnSlabEdgeWhileDescending(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var rider = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(rider.getUUID()));
        helper.assertTrue(rider.startRiding(dragon, true, false) && dragon.getControllingPassenger() == rider, "Missing rider");
        helper.setBlock(POS, Blocks.STONE_SLAB);
        BlockPos slab = helper.absolutePos(POS);
        dragon.setPos(slab.getX() - 0.25, slab.getY() + 0.75, slab.getZ() + 0.5);
        dragon.setNoGravity(true);
        dragon.setHovering(true);
        dragon.down(true);
        dragon.updateRider();
        helper.assertTrue(dragon.isHovering(), "Do not land above the slab");
        dragon.setPos(dragon.getX(), slab.getY() + 0.5, dragon.getZ());
        dragon.setOnGround(false);
        dragon.updateRider();
        helper.assertTrue(!dragon.isHovering() && !dragon.isFlying() && !dragon.isNoGravity(), "Hover landing failed");
        rider.zza = 1;
        dragon.setFlying(true);
        dragon.updateRider();
        dragon.updateRider();
        helper.assertTrue(!dragon.isHovering() && !dragon.isFlying(), "Holding forward and down must allow walking");
        dragon.discard();
        helper.succeed();
    }

    public static void riddenDragonTakesOffAndFollowsPitch(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var rider = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(rider.getUUID()));
        helper.assertTrue(rider.startRiding(dragon, true, false) && dragon.getControllingPassenger() == rider, "Missing rider");
        helper.setBlock(POS.below(), Blocks.STONE);
        BlockPos floor = helper.absolutePos(POS);
        dragon.setPos(floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5);
        var mode = com.iafenvoy.iceandfire.config.IafCommonConfig.INSTANCE.dragon.happyGhastControl;
        boolean previous = mode.getValue();
        try {
            for (boolean enabled : new boolean[]{false, true}) {
                mode.setValue(enabled);
                rider.zza = 1;
                rider.setXRot(45);
                dragon.up(true);
                for (int i = 0; i < 22; i++) dragon.updateRider();
                helper.assertTrue(dragon.isFlying() && dragon.getFlightInput(rider, 1, 0).y > 0, "W + jump must take off while looking down");
                dragon.up(false);
                Vec3 forward = dragon.getFlightInput(rider, 1, 0.4);
                Vec3 reverse = dragon.getFlightInput(rider, -1, 0);
                helper.assertTrue(forward.x == 0.4 && forward.z > 0 && reverse.z < 0, "Preserve strafe and signed movement");
                helper.assertTrue(enabled ? forward.y < -0.7 && reverse.y > 0.7 : forward.y == 0 && reverse.y == 0, "Unexpected pitch control");
                rider.setXRot(-45);
                helper.assertTrue(enabled ? dragon.getFlightInput(rider, 1, 0).y > 0.7 : dragon.getFlightInput(rider, 1, 0).y == 0, "Upward view");
                dragon.down(true);
                helper.assertTrue(dragon.getFlightInput(rider, 1, 0).y == -1, "X overrides pitch");
                dragon.updateRider();
                helper.assertTrue(!dragon.isFlying() && !dragon.isHovering(), "X must land");
                dragon.down(false);
            }
        } finally {
            mode.setValue(previous);
            dragon.discard();
        }
        helper.succeed();
    }

    public static void riddenWalkingInterruptsBothRoars(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var rider = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(rider.getUUID()));
        helper.assertTrue(rider.startRiding(dragon, true, false) && dragon.getControllingPassenger() == rider, "Missing rider");
        dragon.setAnimation(DragonBaseEntity.ANIMATION_ROAR);
        dragon.setAnimationTick(5);
        rider.zza = 1;
        dragon.updateRider();
        helper.assertTrue(dragon.getAnimation() == DragonBaseEntity.NO_ANIMATION && dragon.getAnimationTick() == 0, "Walking must interrupt a roar");
        dragon.roar();
        helper.assertTrue(dragon.getAnimation() == DragonBaseEntity.NO_ANIMATION, "Cannot start roaring while walking");
        dragon.setAnimation(DragonBaseEntity.ANIMATION_EPIC_ROAR);
        rider.zza = 0;
        rider.xxa = 1;
        dragon.updateRider();
        helper.assertTrue(dragon.getAnimation() == DragonBaseEntity.NO_ANIMATION, "Strafing must interrupt an epic roar");
        dragon.setAnimation(DragonBaseEntity.ANIMATION_BITE);
        dragon.updateRider();
        helper.assertTrue(dragon.getAnimation() == DragonBaseEntity.ANIMATION_BITE, "Do not interrupt biting");
        dragon.discard();
        helper.succeed();
    }

    public static void riddenDragonCanClearAForwardObstacle(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var rider = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(rider.getUUID()));
        helper.assertTrue(rider.startRiding(dragon, true, false) && dragon.getControllingPassenger() == rider,
                "The player must control the dragon");
        helper.setBlock(POS, Blocks.STONE);
        dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(0);
        // The client stops at the wall and sends no blocked displacement. The server still receives forward input.
        BlockPos wall = helper.absolutePos(POS);
        dragon.setPos(wall.getX() - (dragon.getBoundingBox().maxX - dragon.getX()) - 0.01, wall.getY(), wall.getZ() + 0.5);
        rider.setYRot(-90);
        rider.zza = 1;
        dragon.updateRider();
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.AIR), "Unexpected block at " + POS);
        dragon.discard();
        helper.succeed();
    }

    public static void pursuingDragonDoesNotBreakAChestThatBlocksMovement(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        var target = helper.spawnWithNoFreeWill(EntityType.PIG, POS.east(2));
        dragon.setTarget(target);
        helper.setBlock(POS, Blocks.CHEST);
        helper.assertTrue(helper.getBlockState(POS).is(com.iafenvoy.iceandfire.registry.tag.IafBlockTags.DRAGON_BLOCK_BREAK_BLACKLIST),
                "The roost chest must be in the dragon block-break blacklist");
        dragon.move(MoverType.SELF, new Vec3(0.75, 0, 0));
        helper.assertTrue(dragon.horizontalCollision, "The chest must block movement");
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.CHEST), "Unexpected block at " + POS);
        target.discard();
        dragon.discard();
        helper.succeed();
    }

    public static void stuckDragonRequiresAContinuouslyBlockedPath(GameTestHelper helper) {
        var dragon = dragonFacingObstruction(helper);
        dragon.setNoGravity(true);
        helper.setBlock(POS, Blocks.STONE);
        dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(0);
        BlockPos destination = helper.absolutePos(POS.east(3));
        Path path = new Path(java.util.List.of(new Node(destination.getX(), destination.getY(), destination.getZ())), destination, true);
        helper.assertTrue(dragon.getNavigation().moveTo(path, 1), "The dragon must have an active path");
        helper.onEachTick(() -> {
            dragon.move(MoverType.SELF, new Vec3(0.75, 0, 0));
            dragon.setNoGravity(true);
            if (helper.getTick() < 80) {
                helper.assertTrue(helper.getBlockState(POS).is(Blocks.STONE), "Unexpected block at " + POS);
            } else if (helper.getBlockState(POS).isAir()) {
                dragon.discard();
                helper.succeed();
            }
        });
    }

    private static DragonBaseEntity dragonFacingObstruction(GameTestHelper helper) {
        var dragon = helper.spawnWithNoFreeWill(IafEntities.FIRE_DRAGON.get(), POS.west(2));
        dragon.growDragon(60);
        dragon.refreshDimensions();
        BlockPos wall = helper.absolutePos(POS);
        dragon.setPos(wall.getX() - (dragon.getBoundingBox().maxX - dragon.getX()) - 0.25, wall.getY(), wall.getZ() + 0.5);
        return dragon;
    }

    public static void lightningDragonsteelArmorUsesLightningIngots(GameTestHelper helper) {
        ItemStack lightningIngot = new ItemStack(IafItems.DRAGONSTEEL_LIGHTNING_INGOT.get());
        ItemStack iceIngot = new ItemStack(IafItems.DRAGONSTEEL_ICE_INGOT.get());
        for (var item : java.util.List.of(IafItems.DRAGONSTEEL_LIGHTNING_HELMET, IafItems.DRAGONSTEEL_LIGHTNING_CHESTPLATE,
                IafItems.DRAGONSTEEL_LIGHTNING_LEGGINGS, IafItems.DRAGONSTEEL_LIGHTNING_BOOTS)) {
            ItemStack armor = new ItemStack(item.get());
            armor.setDamageValue(10);
            helper.assertTrue(armor.isValidRepairItem(lightningIngot), "Lightning ingot rejected by " + armor);
            helper.assertTrue(!armor.isValidRepairItem(iceIngot), "Ice ingot accepted by " + armor);
        }
        helper.succeed();
    }

    public static void loomAppliesIceAndFireBannerPatterns(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var patternItems = BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getKey().identifier().getNamespace().equals("iceandfire")
                        && entry.getKey().identifier().getPath().startsWith("banner_pattern_"))
                .toList();
        helper.assertTrue(!patternItems.isEmpty(), "No Ice and Fire banner pattern items registered");
        LoomMenu vanillaLoom = new LoomMenu(0, player.getInventory());
        helper.assertTrue(vanillaLoom.getPatternSlot().mayPlace(new ItemStack(Items.CREEPER_BANNER_PATTERN)),
                "Loom rejected a vanilla pattern after merging tags");
        for (var entry : patternItems) {
            var id = entry.getKey().identifier();
            ItemStack patternItem = entry.getValue().getDefaultInstance();
            LoomMenu loom = new LoomMenu(0, player.getInventory());
            loom.getBannerSlot().set(new ItemStack(Items.WHITE_BANNER));
            loom.getDyeSlot().set(new ItemStack(Items.RED_DYE));

            loom.setCarried(patternItem.copy());
            loom.clicked(loom.getPatternSlot().index, 0, ContainerInput.PICKUP, player);
            helper.assertTrue(loom.getPatternSlot().getItem().is(entry.getValue()) && loom.getCarried().isEmpty(),
                    "Loom rejected manual placement for " + id);
            loom.getPatternSlot().set(ItemStack.EMPTY);

            int firstInventorySlot = 4;
            loom.getSlot(firstInventorySlot).set(patternItem);
            loom.clicked(firstInventorySlot, 0, ContainerInput.QUICK_MOVE, player);
            helper.assertTrue(loom.getPatternSlot().getItem().is(entry.getValue()) && !loom.getSlot(firstInventorySlot).hasItem(),
                    "Loom rejected shift-click for " + id);

            var patternId = id.withPath(id.getPath().substring("banner_pattern_".length()));
            helper.assertTrue(loom.clickMenuButton(player, 0), "Loom offered no pattern for " + id);
            var result = loom.getResultSlot().getItem().get(DataComponents.BANNER_PATTERNS);
            helper.assertTrue(result != null && result.layers().size() == 1
                            && result.layers().getFirst().pattern().is(patternId)
                            && result.layers().getFirst().color() == DyeColor.RED,
                    "Loom produced the wrong banner for " + id);
        }
        helper.succeed();
    }

    public static void dragonVariantsLoadWithSpeciesDefaults(GameTestHelper helper) {
        var level = helper.getLevel();
        var lightning = IafEntities.LIGHTNING_DRAGON.get().create(level, EntitySpawnReason.COMMAND);
        var ice = IafEntities.ICE_DRAGON.get().create(level, EntitySpawnReason.COMMAND);
        var fire = IafEntities.FIRE_DRAGON.get().create(level, EntitySpawnReason.COMMAND);
        helper.assertTrue(lightning.getVariant().equals("electric") && ice.getVariant().equals("blue")
                && fire.getVariant().equals("red"), "New dragons must start with their species' colors");
        assertSavedDragonVariant(helper, lightning, null, "electric");
        assertSavedDragonVariant(helper, lightning, IntTag.valueOf(2), "copper");
        assertSavedDragonVariant(helper, lightning, IntTag.valueOf(-1), "electric");
        assertSavedDragonVariant(helper, lightning, IntTag.valueOf(99), "electric");
        assertSavedDragonVariant(helper, lightning, StringTag.valueOf(""), "electric");
        assertSavedDragonVariant(helper, lightning, StringTag.valueOf("bad color"), "electric");
        assertSavedDragonVariant(helper, lightning, StringTag.valueOf("removed_color"), "electric");
        assertSavedDragonVariant(helper, lightning, StringTag.valueOf("red"), "electric");
        assertSavedDragonVariant(helper, lightning, StringTag.valueOf("iceandfire:black"), "black");
        assertSavedDragonVariant(helper, ice, IntTag.valueOf(1), "white");
        assertSavedDragonVariant(helper, fire, StringTag.valueOf("red"), "red");
        assertSavedDragonVariant(helper, fire, IntTag.valueOf(3), "gray");
        helper.succeed();
    }

    private static void assertSavedDragonVariant(GameTestHelper helper, DragonBaseEntity dragon, Tag variant, String expected) {
        CompoundTag tag = new CompoundTag();
        if (variant != null) tag.put("Variant", variant);
        var problems = new ProblemReporter.Collector();
        dragon.load(TagValueInput.create(problems, helper.getLevel().registryAccess(), tag));
        helper.assertTrue(!problems.getReport().contains("Variant"), problems.getReport());
        helper.assertTrue(dragon.getDragonColor().getName().equals(expected)
                        && (dragon.getVariant().equals(expected) || dragon.getVariant().equals("iceandfire:" + expected)),
                "Expected color " + expected + " for saved Variant=" + variant + ", got " + dragon.getVariant());
    }

    public static void deathWormDropsUseVariantTables(GameTestHelper helper) {
        DeathWormLootRegression.run(helper.getLevel());
        helper.succeed();
    }

    public static void hydraHeartCuriosHonorsHealthBracketsAndDuration(GameTestHelper helper) {
        var config = com.iafenvoy.iceandfire.config.IafCommonConfig.INSTANCE.tools;
        boolean originalNerfed = config.hydraHeartNerfedBrackets.getValue();
        int originalDuration = config.hydraHeartRegenDuration.getValue();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                .orElseThrow(() -> new AssertionError("test player has no Curios inventory capability"));
        // Mock players do not log in, so initialize the inventory from loaded slot data.
        inventory.reset();
        var charm = inventory.getStacksHandler("charm")
                .orElseThrow(() -> new AssertionError("test player has no charm slot")).getStacks();
        var heart = new ItemStack(IafItems.HYDRA_HEART.get());
        charm.setStackInSlot(0, heart);
        var curio = top.theillusivec4.curios.api.CuriosApi.getCurio(charm.getStackInSlot(0))
                .orElseThrow(() -> new AssertionError("Hydra Heart has no registered Curios item capability"));
        var context = new top.theillusivec4.curios.api.SlotContext("charm", player, 0, false, true);
        try {
            config.hydraHeartRegenDuration.setValue(160);
            float[] healthFractions = {1F, 0.9F, 0.75F, 0.74F, 0.5F, 0.49F, 0.25F, 0.24F};
            int[][] amplifiers = {{-1, 0, 0, 1, 1, 2, 2, 3}, {-1, -1, -1, 0, 0, 1, 1, 2}};
            for (int mode = 0; mode < 2; mode++) {
                config.hydraHeartNerfedBrackets.setValue(mode == 1);
                for (int i = 0; i < healthFractions.length; i++) {
                    player.removeEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
                    player.setHealth(player.getMaxHealth() * healthFractions[i]);
                    curio.curioTick(context);
                    var effect = player.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
                    String scenario = "Curios heart at health " + healthFractions[i] + ", nerfed=" + (mode == 1);
                    if (amplifiers[mode][i] < 0)
                        helper.assertTrue(effect == null, scenario + " applied unexpected regeneration");
                    else {
                        helper.assertTrue(effect != null, scenario + " did not apply regeneration");
                        helper.assertTrue(effect.getAmplifier() == amplifiers[mode][i], scenario + " used the wrong bracket");
                        helper.assertTrue(effect.getDuration() == 160, scenario + " ignored the configured duration");
                    }
                }
            }
        } finally {
            config.hydraHeartNerfedBrackets.setValue(originalNerfed);
            config.hydraHeartRegenDuration.setValue(originalDuration);
            charm.setStackInSlot(0, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    public static void hydraHeartInventoryHonorsHotbarAndExistingEffects(GameTestHelper helper) {
        var config = com.iafenvoy.iceandfire.config.IafCommonConfig.INSTANCE.tools;
        boolean originalNerfed = config.hydraHeartNerfedBrackets.getValue();
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var heart = new ItemStack(IafItems.HYDRA_HEART.get());
        try {
            config.hydraHeartNerfedBrackets.setValue(false);
            player.setHealth(player.getMaxHealth() * 0.2F);
            for (int slot : new int[]{0, 8, 9, 35}) {
                player.getInventory().clearContent();
                player.removeEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
                player.getInventory().setItem(slot, heart);
                heart.inventoryTick(helper.getLevel(), player, null);
                var effect = player.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
                helper.assertTrue((effect != null) == (slot < 9), "wrong heart activation in inventory slot " + slot);
                if (effect != null)
                    helper.assertTrue(effect.getAmplifier() == 3, "hotbar heart lost its low-health bracket");
            }
            player.getInventory().clearContent();
            player.getInventory().setItem(0, heart);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 1200, 4));
            heart.inventoryTick(helper.getLevel(), player, null);
            var stronger = player.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
            helper.assertTrue(stronger != null && stronger.getAmplifier() == 4 && stronger.getDuration() == 1200,
                    "heart replaced a stronger regeneration effect");
        } finally {
            config.hydraHeartNerfedBrackets.setValue(originalNerfed);
        }
        helper.succeed();
    }

    public static void birdFlightSurvivesAnEmptyFlock(GameTestHelper helper) throws Exception {
        var bird = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS);
        var leader = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS.above());
        var flock = StymphalianBirdFlock.createFlock(leader);
        leader.flock = flock;
        leader.discard();
        bird.flock = flock;
        var speed = StymphalianBirdEntity.class.getDeclaredMethod("getFlySpeed", boolean.class);
        speed.setAccessible(true);
        helper.assertTrue((float) speed.invoke(bird, false) == 2F, "Leaderless flight did not use the normal speed");
        bird.setFlying(true);
        bird.airTarget = bird.blockPosition().above(5);
        bird.aiStep();
        helper.assertTrue(Double.isFinite(bird.getDeltaMovement().lengthSqr()), "Leaderless flight produced invalid motion");
        helper.succeed();
    }

    public static void dragonCorpsesRemainHarvestable(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (var type : java.util.List.of(IafEntities.FIRE_DRAGON.get(), IafEntities.ICE_DRAGON.get(), IafEntities.LIGHTNING_DRAGON.get())) {
            DragonBaseEntity dragon = (DragonBaseEntity) helper.spawnWithNoFreeWill(type, POS);
            dragon.setAgeInDays(75);
            dragon.setHealth(0);
            dragon.setModelDead(true);
            helper.assertTrue(dragon.isModelDead() && dragon.isAlive(), "Original corpse interaction state was not restored");
            for (var part : dragon.getParts())
                helper.assertTrue(part.isPickable(), "Corpse part must remain selectable for harvesting");
            helper.assertTrue(dragon.isPickable(), "Corpse body must remain selectable for harvesting");
            int stage = dragon.getDeathStage();
            player.interactOn(dragon, InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
            helper.assertTrue(dragon.getDeathStage() == stage + 1 && !dragon.isRemoved(), "Corpse harvesting was broken");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            player.interactOn(dragon, InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
            helper.assertTrue(dragon.getDeathStage() == stage + 2 && player.getInventory().countItem(dragon.getBloodItem()) == 1,
                    "Bottle interaction did not harvest blood");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            for (var part : dragon.getParts()) {
                dragon.setDeathStage(0);
                player.interactOn(part, InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
                helper.assertTrue(dragon.getDeathStage() == 1, "Corpse part did not forward empty-hand harvesting");
                int blood = player.getInventory().countItem(dragon.getBloodItem());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
                player.interactOn(part, InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
                helper.assertTrue(dragon.getDeathStage() == 2 && player.getInventory().countItem(dragon.getBloodItem()) == blood + 1,
                        "Corpse part did not forward blood harvesting");
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            dragon.discard();
        }
        helper.succeed();
    }

    public static void hippogryphFliesWithinLocalAltitudeAndLands(GameTestHelper helper) {
        // The 26.x test world has no terrain outside individual templates.
        // Put the flight arena above the other fixtures so tests cannot obstruct each other.
        var floor = POS.above(32);
        var arenaChunk = new net.minecraft.world.level.ChunkPos(helper.absolutePos(floor).getX() >> 4, helper.absolutePos(floor).getZ() >> 4);
        var forced = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            var chunk = new net.minecraft.world.level.ChunkPos(arenaChunk.x() + x, arenaChunk.z() + z);
            if (helper.getLevel().setChunkForced(chunk.x(), chunk.z(), true)) forced.add(chunk);
        }
        for (int x = -40; x <= 40; x++) for (int z = -40; z <= 40; z++)
            helper.setBlock(floor.offset(x, 0, z), Blocks.STONE);
        var hippo = helper.spawn(IafEntities.HIPPOGRYPH.get(), floor.above(6));
        hippo.setNoAi(false);
        hippo.setTame(true, false);
        hippo.getRandom().setSeed(291);
        hippo.setHovering(true);
        double startY = hippo.getY(), startX = hippo.getX(), startZ = hippo.getZ();
        double[] distance = {0};
        helper.onEachTick(() -> {
            helper.assertTrue(hippo.getY() <= startY + 14, "Hippogryph climbed without an altitude target");
            helper.assertTrue(hippo.getDeltaMovement().y >= -0.4, "Hippogryph stopped flying before touchdown");
            distance[0] = Math.max(distance[0], Math.hypot(hippo.getX() - startX, hippo.getZ() - startZ));
            if (helper.getTick() > 40 && hippo.onGround() && !hippo.isFlying() && !hippo.isHovering()) {
                helper.assertTrue(distance[0] > 1, "Hippogryph hovered without selecting a flight destination");
                helper.assertTrue(!hippo.isNoGravity(), "Landing did not restore gravity");
                hippo.discard();
                forced.forEach(chunk -> helper.getLevel().setChunkForced(chunk.x(), chunk.z(), false));
                helper.succeed();
            }
        });
    }

    public static void gravelTransformsUseTheCommonTag(GameTestHelper helper) {
        var transforms = java.util.List.<java.util.function.UnaryOperator<net.minecraft.world.level.block.state.BlockState>>of(
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockFire,
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockIce,
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockLightning);
        var outputs = java.util.List.of(IafBlocks.CHARRED_GRAVEL.get(), IafBlocks.FROZEN_GRAVEL.get(), IafBlocks.CRACKLED_GRAVEL.get());
        // Test-only tag entries stand in for third-party gravel and sand blocks.
        for (var input : java.util.List.of(Blocks.GRAVEL, Blocks.WHITE_CONCRETE_POWDER, Blocks.GRAY_CONCRETE_POWDER,
                Blocks.SAND, Blocks.RED_SAND, Blocks.YELLOW_CONCRETE_POWDER)) {
            var original = input.defaultBlockState();
            helper.assertTrue(original.is(com.iafenvoy.iceandfire.registry.tag.CommonBlockTags.GRAVELS)
                            || original.is(net.minecraft.tags.BlockTags.SAND),
                    "Missing gravel/sand tag entry: " + input);
            for (int i = 0; i < transforms.size(); i++) {
                var result = transforms.get(i).apply(original);
                helper.assertTrue(result.is(outputs.get(i)) && result.getValue(com.iafenvoy.iceandfire.item.block.FallingReturningStateBlock.REVERTS),
                        "Element " + i + " did not transform tagged gravel/sand: " + input);
            }
        }
        for (var input : java.util.List.of(Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL, Blocks.GLASS)) {
            for (var transform : transforms)
                helper.assertTrue(transform.apply(input.defaultBlockState()).equals(input.defaultBlockState()),
                        "Protected or unrelated block was transformed: " + input);
        }
        helper.succeed();
    }

    public static void cobblestoneTransformsUseTheCommonTag(GameTestHelper helper) {
        var transforms = java.util.List.<java.util.function.UnaryOperator<net.minecraft.world.level.block.state.BlockState>>of(
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockFire,
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockIce,
                com.iafenvoy.iceandfire.entity.util.dragon.IafDragonDestructionManager::transformBlockLightning);
        var outputs = java.util.List.of(IafBlocks.CHARRED_COBBLESTONE.get(), IafBlocks.FROZEN_COBBLESTONE.get(), IafBlocks.CRACKLED_COBBLESTONE.get());
        var stoneOutputs = java.util.List.of(IafBlocks.CHARRED_STONE.get(), IafBlocks.FROZEN_STONE.get(), IafBlocks.CRACKLED_STONE.get());
        // Bricks have neither a cobblestone name nor the vanilla base-stone tag.
        for (var input : java.util.List.of(Blocks.COBBLESTONE, Blocks.BRICKS, Blocks.STONE_BRICKS)) {
            helper.assertTrue(input.defaultBlockState().is(com.iafenvoy.iceandfire.registry.tag.CommonBlockTags.COBBLESTONES),
                    "Missing shared cobblestone tag entry: " + input);
            for (int i = 0; i < transforms.size(); i++) {
                var result = transforms.get(i).apply(input.defaultBlockState());
                helper.assertTrue(result.is(outputs.get(i)) && result.getValue(com.iafenvoy.iceandfire.item.block.ReturningStateBlock.REVERTS),
                        "Element " + i + " did not transform tagged cobblestone: " + input);
            }
        }
        for (int i = 0; i < transforms.size(); i++) {
            helper.assertTrue(transforms.get(i).apply(Blocks.STONE.defaultBlockState()).is(stoneOutputs.get(i)),
                    "Natural stone was incorrectly classified as cobblestone for element " + i);
            for (var input : java.util.List.of(Blocks.COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE_WALL, Blocks.GLASS))
                helper.assertTrue(transforms.get(i).apply(input.defaultBlockState()).equals(input.defaultBlockState()),
                        "Untagged block was classified by its name: " + input);
        }
        helper.succeed();
    }

    public static void forgeBreathPreservesBlockCentersAtLargeCoordinates(GameTestHelper helper) throws Exception {
        var target = new java.util.concurrent.atomic.AtomicReference<net.minecraft.world.phys.Vec3>();
        java.util.function.Consumer<com.iafenvoy.iceandfire.event.DragonFireEvent> capture = event -> {
            target.set(new net.minecraft.world.phys.Vec3(event.getTargetX(), event.getTargetY(), event.getTargetZ()));
            // Inspect the requested target without attacking unloaded blocks far from the fixture.
            event.setCanceled(true);
        };
        var breath = DragonBaseEntity.class.getDeclaredMethod("breathFireAtPos", BlockPos.class);
        breath.setAccessible(true);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(capture);
        try {
            for (var type : java.util.List.of(IafEntities.FIRE_DRAGON.get(), IafEntities.ICE_DRAGON.get(), IafEntities.LIGHTNING_DRAGON.get())) {
                DragonBaseEntity dragon = (DragonBaseEntity) helper.spawnWithNoFreeWill(type, POS);
                try {
                    dragon.setAgeInDays(75);
                    dragon.setBreathingFire(true);
                    dragon.fireBreathTicks = 40;
                    for (var pos : java.util.List.of(BlockPos.ZERO,
                            new BlockPos(8_388_608, 100, 8_388_609), new BlockPos(-8_388_609, 100, -8_388_608),
                            new BlockPos(29_000_001, 100, -29_000_001))) {
                        target.set(null);
                        breath.invoke(dragon, pos);
                        helper.assertTrue(net.minecraft.world.phys.Vec3.atCenterOf(pos).equals(target.get()),
                                "Forge breath target lost precision: type=" + type + ", block=" + pos + ", target=" + target.get());
                    }
                } finally { dragon.discard(); }
            }
        } finally { net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(capture); }
        helper.succeed();
    }

    public static void forgeSelectsAnAwakeAdultAndRejectsBlockedRays(GameTestHelper helper) {
        var pos = POS.above(64);
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            var block = y != 0 && x != 0 && z != 0 ? IafBlocks.DRAGON_BONE_BLOCK.get() : IafBlocks.DRAGONFORGE_LIGHTNING_BRICK.get();
            helper.setBlock(pos.offset(x, y, z), block);
        }
        helper.setBlock(pos, IafBlocks.DRAGONFORGE_LIGHTNING_CORE_DISABLED.get());
        var inputPos = pos.north();
        helper.setBlock(inputPos, IafBlocks.DRAGONFORGE_LIGHTNING_INPUT.get());
        DragonForgeBlockEntity core = helper.getBlockEntity(pos, DragonForgeBlockEntity.class);
        core.setItem(0, new ItemStack(Items.IRON_INGOT));
        core.setItem(1, new ItemStack(IafItems.LIGHTNING_DRAGON_BLOOD.get()));
        DragonForgeInputBlockEntity input = helper.getBlockEntity(inputPos, DragonForgeInputBlockEntity.class);
        helper.assertTrue(input.isAssembled(), "Test lightning forge must be ready");
        var dragonPos = helper.absolutePos(inputPos).offset(0, 0, -16);
        var rejected = helper.spawnWithNoFreeWill(IafEntities.LIGHTNING_DRAGON.get(), inputPos);
        rejected.setPos(dragonPos.getX() + 0.5, dragonPos.getY(), dragonPos.getZ() + 0.5);
        rejected.setTame(true, false);
        rejected.setAgeInDays(0);
        var adult = helper.spawnWithNoFreeWill(IafEntities.LIGHTNING_DRAGON.get(), inputPos);
        adult.setAgeInDays(75);
        adult.setPos(dragonPos.getX() + 0.5, dragonPos.getY(), dragonPos.getZ() + 0.5);
        adult.setYRot(0);
        adult.setTame(true, false);
        helper.assertTrue(!adult.isChained(), "Unchained dragon incorrectly reports chained");
        helper.assertTrue(!input.canDragonFuel(rejected), "Baby was eligible to fuel forge");
        rejected.setAgeInDays(75);
        rejected.setInSittingPose(true);
        helper.assertTrue(!input.canDragonFuel(rejected), "Sleeping dragon was eligible to fuel forge");
        var ray = helper.getLevel().clip(new net.minecraft.world.level.ClipContext(adult.getHeadPosition(),
                net.minecraft.world.phys.Vec3.atCenterOf(input.getBlockPos()), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, adult));
        helper.assertTrue(input.canDragonFuel(adult), "Adult rejected: alive=" + adult.isAlive() + ", sleeping=" + adult.isSleeping()
                + ", baby=" + adult.isBaby() + ", head=" + adult.getHeadPosition() + ", ray=" + ray.getBlockPos() + ", input=" + input.getBlockPos());
        DragonForgeInputBlockEntity.tick(helper.getLevel(), input.getBlockPos(), input.getBlockState(), input);
        helper.assertTrue(input.getBlockPos().equals(adult.burningTarget), "Unavailable dragon prevented adult selection");
        adult.updateBurnTarget();
        helper.assertTrue(adult.isBreathingFire() && input.getBlockPos().equals(adult.burningTarget), "Lure and breath eligibility disagree");
        adult.fireBreathTicks = 40;
        adult.burnProgress = 40;
        for (int seed = 0; seed < 32; seed++) {
            adult.getRandom().setSeed(seed);
            core.lastDragonFlameTimer = 0;
            adult.updateBurnTarget();
            helper.assertTrue(core.lastDragonFlameTimer > 0, "Lightning breath did not transfer power into the forge: seed=" + seed
                    + ", target=" + adult.burningTarget + ", head=" + adult.getHeadPosition()
                    + ", visible=" + adult.canPositionBeSeen(input.getBlockPos().getX() + 0.5, input.getBlockPos().getY() + 0.5, input.getBlockPos().getZ() + 0.5)
                    + ", requestedTarget=" + new net.minecraft.world.phys.Vec3(adult.burnParticleX, adult.burnParticleY, adult.burnParticleZ)
                    + ", stage=" + adult.getDragonStage() + ", breathing=" + adult.isActuallyBreathingFire());
        }
        rejected.setInSittingPose(false);
        rejected.setModelDead(true);
        helper.assertTrue(!input.canDragonFuel(rejected), "Corpse was eligible to fuel forge");
        adult.setTame(false, false);
        helper.assertTrue(!input.canDragonFuel(adult), "Wild unchained dragon was eligible to fuel forge");
        com.iafenvoy.iceandfire.data.component.ChainData.get(adult).attachChain(rejected.getUUID());
        helper.assertTrue(adult.isChained() && input.canDragonFuel(adult), "Chained adult cannot fuel forge");
        var middle = adult.getHeadPosition().lerp(net.minecraft.world.phys.Vec3.atCenterOf(input.getBlockPos()), 0.5);
        var obstruction = net.minecraft.core.BlockPos.containing(middle);
        var previous = helper.getLevel().getBlockState(obstruction);
        try {
            helper.getLevel().setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
            helper.assertTrue(!input.canDragonFuel(adult), "Obstructed head-to-forge ray was accepted");
            adult.updateBurnTarget();
            helper.assertTrue(adult.burningTarget == null && !adult.isBreathingFire(), "Blocked input retained its burn target");
        } finally {
            helper.getLevel().setBlockAndUpdate(obstruction, previous);
            adult.discard();
            rejected.discard();
        }
        helper.succeed();
    }


    public static void iceDragonEndRestrictionHonorsConfigAndDimension(GameTestHelper helper) {
        var option = com.iafenvoy.iceandfire.config.IafCommonConfig.INSTANCE.worldGen.preventIceDragonStructuresInEnd;
        helper.assertTrue(option.getDefaultValue(), "End restriction must default to enabled");
        boolean previous = option.getValue();
        var chunk = helper.getLevel().getChunkAt(helper.absolutePos(POS));
        var savedStarts = new java.util.HashMap<>(chunk.getAllStarts());
        var registry = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        try {
            for (boolean enabled : new boolean[]{true, false}) {
                option.setValue(enabled);
                for (var dimension : java.util.List.of(net.minecraft.world.level.Level.END,
                        net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER)) {
                    var level = helper.getLevel().getServer().getLevel(dimension);
                    helper.assertTrue(level != null, "Missing test dimension: " + dimension);
                    for (String type : java.util.List.of("ice", "fire", "lightning")) {
                        for (String kind : java.util.List.of("cave", "roost")) {
                            var structure = registry.getValue(com.iafenvoy.iceandfire.IceAndFire.id(type + "_dragon_" + kind));
                            helper.assertTrue(structure != null, "Missing dragon structure");
                            var pieces = new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(
                                    new net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces.BuriedTreasurePiece(BlockPos.ZERO)));
                            var start = new net.minecraft.world.level.levelgen.structure.StructureStart(structure, chunk.getPos(), 0, pieces);
                            helper.assertTrue(start.isValid(), "Test structure start must be valid");
                            level.structureManager().setStartForStructure(net.minecraft.core.SectionPos.of(chunk.getPos(), 0), structure, start, chunk);
                            boolean blocked = enabled && dimension.equals(net.minecraft.world.level.Level.END) && type.equals("ice");
                            helper.assertTrue(chunk.getStartForStructure(structure) == (blocked
                                            ? net.minecraft.world.level.levelgen.structure.StructureStart.INVALID_START : start),
                                    "Wrong start stored for " + dimension + "/" + type + "/" + kind + ", enabled=" + enabled);
                        }
                    }
                }
            }
        } finally {
            option.setValue(previous);
            chunk.setAllStarts(savedStarts);
        }
        helper.succeed();
    }


    public static void shakePreyDamagesAndReleasesPlayersOnServer(GameTestHelper helper) {
        verifyShakePrey(helper, true, false);
        helper.succeed();
    }

    public static void shakePreyFeedsForMobsButDoesNotHealFromRejectedDamage(GameTestHelper helper) {
        verifyShakePrey(helper, false, false);
        verifyShakePrey(helper, false, true);
        helper.succeed();
    }

    private static void verifyShakePrey(GameTestHelper helper, boolean playerPrey, boolean invulnerable) {
        for (var type : java.util.List.of(IafEntities.FIRE_DRAGON.get(), IafEntities.ICE_DRAGON.get(), IafEntities.LIGHTNING_DRAGON.get())) {
            for (int age : new int[]{75, 100}) {
                DragonBaseEntity dragon = (DragonBaseEntity) helper.spawnWithNoFreeWill(type, POS);
                dragon.setAgeInDays(age);
                dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(2);
                dragon.setHunger(50);
                dragon.setHealth(dragon.getMaxHealth() / 2);
                net.minecraft.world.entity.LivingEntity prey = playerPrey ? helper.makeMockPlayer(GameType.SURVIVAL)
                        : helper.spawnWithNoFreeWill(EntityType.COW, POS);
                prey.setInvulnerable(invulnerable);
                helper.assertTrue(prey.startRiding(dragon, true, false), "test prey failed to mount dragon");
                float oldPreyHealth = prey.getHealth(), oldDragonHealth = dragon.getHealth();
                dragon.setAnimation(DragonBaseEntity.ANIMATION_SHAKEPREY);
                dragon.setAnimationTick(55);
                dragon.positionRider(prey, net.minecraft.world.entity.Entity::setPos);
                helper.assertTrue(prey.getVehicle() == dragon && prey.getHealth() == oldPreyHealth,
                        "shake-prey damaged or released prey before tick 56");
                dragon.setAnimationTick(56);
                dragon.positionRider(prey, net.minecraft.world.entity.Entity::setPos);
                helper.assertTrue(!prey.isPassenger(), "server did not release prey after the bite");
                float expectedHealth = invulnerable ? oldPreyHealth : oldPreyHealth - 4;
                helper.assertTrue(prey.getHealth() == expectedHealth, "server shake-prey damage changed");
                boolean heals = !invulnerable && com.iafenvoy.iceandfire.config.IafCommonConfig.INSTANCE.dragon.canHealFromBiting.getValue();
                helper.assertTrue(dragon.getHealth() == oldDragonHealth + (heals ? 2 : 0), "bite healing changed");
                helper.assertTrue(dragon.getHunger() == (playerPrey ? 50 : 51), "player/mob feeding rule changed");
                dragon.positionRider(prey, net.minecraft.world.entity.Entity::setPos);
                helper.assertTrue(prey.getHealth() == expectedHealth && dragon.getHunger() == (playerPrey ? 50 : 51),
                        "released prey was processed twice");
                prey.discard();
                dragon.discard();
            }
        }
    }

    public static void searchCooldownDoesNotMissEitherSchedulerPhase(GameTestHelper helper) {
        for (int phase = 0; phase < 4; phase++) {
            SearchCooldown cooldown = new SearchCooldown(4);
            int searches = 0;
            for (int time = phase; time < 400 + phase; time += 2)
                if (cooldown.isReady(time)) searches++;
            helper.assertTrue(searches == 100, "searches must progress in every scheduler phase");
            helper.assertTrue(cooldown.isReady(0), "world clock rollback must not stall searches");
        }
        helper.succeed();
    }

    public static void coreStateChangesPreserveInventoryAndIdentity(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.DRAGONFORGE_FIRE_CORE_DISABLED.get());
        DragonForgeBlockEntity forge = helper.getBlockEntity(POS, DragonForgeBlockEntity.class);
        forge.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        BlockPos absolute = helper.absolutePos(POS);
        for (int i = 0; i < 6; i++) {
            DragonForgeCoreBlock.setState(IafDragonTypes.FIRE, i % 2 == 0, helper.getLevel(), absolute);
            helper.assertTrue(helper.getBlockEntity(POS, DragonForgeBlockEntity.class) == forge, "core transition replaced the block entity");
            helper.assertTrue(!forge.isRemoved() && forge.getItem(0).getCount() == 7, "core transition lost inventory");
            helper.assertTrue(forge.getBlockState() == helper.getBlockState(POS), "core retained a stale block state");
        }
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(absolute).inflate(2)).isEmpty(), "transition dropped inventory");
        helper.setBlock(POS, Blocks.AIR);
        int count = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new net.minecraft.world.phys.AABB(absolute).inflate(2)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertTrue(count == 7, "actual removal must drop inventory once");
        helper.succeed();
    }

    private static DragonForgeBlockEntity assembledForge(GameTestHelper helper) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            var block = y != 0 && x != 0 && z != 0 ? IafBlocks.DRAGON_BONE_BLOCK.get() : IafBlocks.DRAGONFORGE_FIRE_BRICK.get();
            helper.setBlock(POS.offset(x, y, z), block);
        }
        helper.setBlock(POS, IafBlocks.DRAGONFORGE_FIRE_CORE_DISABLED.get());
        return helper.getBlockEntity(POS, DragonForgeBlockEntity.class);
    }

    public static void forgeHeatExpiresAndLongProgressRoundTrips(GameTestHelper helper) {
        DragonForgeBlockEntity forge = assembledForge(helper);
        helper.assertTrue(forge.assembled(), "test forge must be assembled");
        forge.setItem(0, new ItemStack(Items.COBBLESTONE, 8));
        forge.transferPower(10);
        for (int i = 0; i < 45; i++) DragonForgeBlockEntity.tick(helper.getLevel(), helper.absolutePos(POS), forge.getBlockState(), forge);
        var registries = helper.getLevel().registryAccess();
        double progress = forge.saveWithoutMetadata(registries).getDoubleOr("CookTime", 0);
        helper.assertTrue(forge.lastDragonFlameTimer == 0 && progress > 0, "test must reach the cooling phase");
        DragonForgeBlockEntity.tick(helper.getLevel(), helper.absolutePos(POS), forge.getBlockState(), forge);
        helper.assertTrue(forge.saveWithoutMetadata(registries).getDoubleOr("CookTime", 0) == progress - 1, "progress did not decay without heat");
        CompoundTag tag = forge.saveWithoutMetadata(registries);
        tag.putDouble("CookTime", 40000.25);
        forge.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
        helper.assertTrue(forge.saveWithoutMetadata(registries).getDoubleOr("CookTime", 0) == 40000.25, "long fractional progress was truncated");
        tag.putInt("CookTime", 123);
        forge.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
        helper.assertTrue(forge.saveWithoutMetadata(registries).getDoubleOr("CookTime", 0) == 123, "legacy integer progress was not loaded");
        helper.succeed();
    }

    public static void forgeRespectsOutputComponentsAndRecipeCopies(GameTestHelper helper) {
        DragonForgeBlockEntity forge = assembledForge(helper);
        forge.setItem(0, new ItemStack(Items.COBBLESTONE));
        ItemStack output = new ItemStack(IafBlocks.ASH.get());
        output.set(DataComponents.CUSTOM_NAME, Component.literal("different components"));
        forge.setItem(2, output);
        helper.assertTrue(!forge.canSmelt(), "different output components must not merge");
        DragonForgeRecipe recipe = new DragonForgeRecipe(Ingredient.of(Items.IRON_INGOT), Ingredient.of(Items.PAPER),
                new net.minecraft.world.item.ItemStackTemplate(Items.DIAMOND, 2), "fire", 100);
        recipe.assemble(new DragonForgeBlockEntity.DragonForgeRecipeInput(forge)).setCount(19);
        helper.assertTrue(recipe.assemble(new DragonForgeBlockEntity.DragonForgeRecipeInput(forge)).getCount() == 2,
                "assemble exposed the shared result template");
        helper.succeed();
    }

    public static void lecternRejectsInvalidButtonsAndStaleMenus(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.LECTERN.get());
        LecternBlockEntity lectern = helper.getBlockEntity(POS, LecternBlockEntity.class);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absolutePos(POS).getCenter());
        lectern.setItem(0, new ItemStack(IafItems.BESTIARY.get()));
        lectern.setItem(1, new ItemStack(IafItems.MANUSCRIPT.get(), 3));
        LecternMenu menu = new LecternMenu(1, lectern, player.getInventory(), new SimpleContainerData(3));
        for (int button : new int[]{-1, 3, Integer.MAX_VALUE, Integer.MIN_VALUE})
            helper.assertTrue(!menu.clickMenuButton(player, button), "invalid button accepted");
        helper.assertTrue(lectern.getItem(1).getCount() == 3, "invalid buttons consumed manuscripts");
        helper.assertTrue(menu.stillValid(player), "nearby menu should be valid");
        player.setPos(helper.absolutePos(POS).getCenter().add(30, 0, 0));
        helper.assertTrue(!menu.stillValid(player), "distant menu stayed valid");
        player.setPos(helper.absolutePos(POS).getCenter());
        helper.setBlock(POS, Blocks.AIR);
        helper.assertTrue(!menu.stillValid(player), "removed lectern stayed valid");
        helper.succeed();
    }

    public static void jarSendsInitialStateAndReleasesOnce(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.JAR_EMPTY.get());
        JarBlockEntity jar = helper.getBlockEntity(POS, JarBlockEntity.class);
        jar.hasPixie = true;
        jar.pixieType = 3;
        jar.hasProduced = true;
        jar.pixieItems.set(0, new ItemStack(Items.DIAMOND));
        var registries = helper.getLevel().registryAccess();
        CompoundTag initial = jar.getUpdateTag(registries);
        helper.assertTrue(initial.getBooleanOr("HasPixie", false) && initial.getIntOr("PixieType", 0) == 3 && initial.getBooleanOr("HasProduced", false), "initial jar sync omitted state");
        jar.releasePixie();
        jar.releasePixie();
        helper.assertTrue(!jar.hasPixie && !jar.hasProduced && jar.pixieItems.getFirst().isEmpty(), "jar release retained saved contents");
        var pixies = helper.getLevel().getEntitiesOfClass(PixieEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(POS)).inflate(3));
        helper.assertTrue(pixies.size() == 1 && pixies.getFirst().getMainHandItem().is(Items.DIAMOND), "release must create exactly one pixie with its item");
        helper.succeed();
    }

    public static void multipartScaleKeepsRegisteredParts(GameTestHelper helper) {
        SeaSerpentEntity serpent = helper.spawnWithNoFreeWill(IafEntities.SEA_SERPENT.get(), POS);
        var parts = serpent.getParts().clone();
        serpent.updateScale(2);
        serpent.updateScale(4);
        for (int i = 0; i < parts.length; i++) {
            helper.assertTrue(parts[i] == serpent.getParts()[i], "scale replaced multipart identity");
            helper.assertTrue(helper.getLevel().dragonParts().contains(parts[i]), "current part is absent from the server registry");
        }
        helper.succeed();
    }

    public static void wormChecksTheWholeVolume(GameTestHelper helper) throws Exception {
        var mob = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        BlockPos origin = helper.absolutePos(POS);
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++)
            helper.setBlock(POS.offset(x, y, z), Blocks.SAND);
        helper.setBlock(POS, Blocks.STONE); // The last voxel is passable; the first is blocked.
        DeathWormNodeMaker evaluator = new DeathWormNodeMaker();
        evaluator.prepare(new PathNavigationRegion(helper.getLevel(), origin.offset(-2, -2, -2), origin.offset(4, 4, 4)), mob);
        for (String field : new String[]{"entityWidth", "entityHeight", "entityDepth"}) {
            var size = net.minecraft.world.level.pathfinder.NodeEvaluator.class.getDeclaredField(field);
            size.setAccessible(true);
            size.setInt(evaluator, 2);
        }
        var isFree = DeathWormNodeMaker.class.getDeclaredMethod("isFree", int.class, int.class, int.class);
        isFree.setAccessible(true);
        helper.assertTrue(isFree.invoke(evaluator, origin.getX(), origin.getY(), origin.getZ()) == PathType.BLOCKED, "solid voxel inside worm volume was ignored");
        evaluator.done();
        helper.succeed();
    }

    public static void flockTargetSurvivesSameTickCleanup(GameTestHelper helper) {
        var leader = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS);
        var flock = StymphalianBirdFlock.createFlock(leader);
        leader.flock = flock;
        var follower = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS.east());
        var dying = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS.west());
        follower.flock = dying.flock = flock;
        flock.addToFlock(follower);
        flock.addToFlock(dying);
        flock.update();
        dying.setHealth(0);
        var newcomer = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS.south());
        newcomer.flock = flock;
        flock.addToFlock(newcomer);
        newcomer.airTarget = null;
        flock.setTarget(leader.blockPosition());
        helper.assertTrue(newcomer.airTarget != null && flock.getLeader() == leader, "Flock lost a live follower during cleanup");
        helper.succeed();
    }

    public static void flockElectsALiveLeaderAfterRemoval(GameTestHelper helper) {
        StymphalianBirdEntity first = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS);
        StymphalianBirdEntity second = helper.spawnWithNoFreeWill(IafEntities.STYMPHALIAN_BIRD.get(), POS.above());
        var flock = StymphalianBirdFlock.createFlock(first);
        first.flock = flock;
        second.flock = flock;
        flock.addToFlock(second);
        flock.addToFlock(second);
        first.discard();
        helper.assertTrue(flock.getLeader() == second, "removed leader was retained or reselected");
        second.discard();
        helper.assertTrue(flock.getLeader() == null, "empty flock retained a leader");
        helper.succeed();
    }

    public static void transformedBlocksReceiveRandomTicks(GameTestHelper helper) {
        var block = (ReturningStateBlock) IafBlocks.CHARRED_DIRT.get();
        helper.setBlock(POS, block.defaultBlockState().setValue(ReturningStateBlock.REVERTS, true));
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 40 && helper.getBlockState(POS).is(block); i++)
            helper.getBlockState(POS).randomTick(helper.getLevel(), helper.absolutePos(POS), random);
        helper.assertTrue(helper.getBlockState(POS).is(Blocks.DIRT), "random ticks did not restore the terrain");
        helper.succeed();
    }

    public static void crystalChecksOwnershipAndClearsSuccessfulBinding(GameTestHelper helper) {
        var owner = new net.neoforged.neoforge.common.util.FakePlayer(helper.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "crystal-test"));
        var dragon = helper.spawnWithNoFreeWill(IafEntities.FIRE_DRAGON.get(), POS);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner.getUUID()));
        dragon.setCrystalBound(true);
        ItemStack crystal = new ItemStack(IafItems.SUMMONING_CRYSTAL_FIRE.get());
        CompoundTag data = new CompoundTag(), binding = new CompoundTag();
        binding.put("DragonUUID", net.minecraft.core.UUIDUtil.AUTHLIB_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, dragon.getUUID()).getOrThrow());
        data.put("Dragon", binding);
        crystal.set(IafDataComponents.CRYSTAL_DRAGON_DATA.get(), data);
        owner.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        DragonPosWorldData positions = DragonPosWorldData.get(helper.getLevel());
        positions.addDragon(dragon.getUUID(), dragon.blockPosition());
        BlockPos destination = helper.absolutePos(POS.offset(2, 0, 0));
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(java.util.UUID.randomUUID()));
        DragonSummoning.request(owner, InteractionHand.MAIN_HAND, destination);
        helper.assertTrue(dragon.isBoundToCrystal() && crystal.has(IafDataComponents.CRYSTAL_DRAGON_DATA.get()), "non-owner summoned the dragon");
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner.getUUID()));
        DragonSummoning.request(owner, InteractionHand.MAIN_HAND, destination);
        helper.assertTrue(!dragon.isBoundToCrystal() && !crystal.has(IafDataComponents.CRYSTAL_DRAGON_DATA.get()), "successful summon retained binding");
        helper.assertTrue(dragon.blockPosition().equals(destination) && positions.getDragonPos(dragon.getUUID()) == null, "summon did not move or clean saved location");
        helper.succeed();
    }

    public static void crystalLoadsAnUnloadedDragonAndReleasesItsTicket(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "unloaded-crystal-test"));
        BlockPos far = helper.absolutePos(POS).offset(1024, 0, 1024);
        level.getChunkAt(far);
        var dragon = IafEntities.FIRE_DRAGON.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        dragon.setPos(far.getCenter());
        dragon.setNoAi(true);
        dragon.setNoGravity(true);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner.getUUID()));
        dragon.setCrystalBound(true);
        level.addFreshEntity(dragon);
        java.util.UUID id = dragon.getUUID();
        ItemStack crystal = new ItemStack(IafItems.SUMMONING_CRYSTAL_FIRE.get());
        CompoundTag data = new CompoundTag(), binding = new CompoundTag();
        binding.put("DragonUUID", net.minecraft.core.UUIDUtil.AUTHLIB_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, id).getOrThrow());
        data.put("Dragon", binding);
        crystal.set(IafDataComponents.CRYSTAL_DRAGON_DATA.get(), data);
        owner.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        BlockPos destination = helper.absolutePos(POS);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dragon.isRemoved() && dragon.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK && level.getEntity(id) == null, "source chunk has not unloaded"))
                .thenExecute(() -> {
                    helper.assertTrue(DragonPosWorldData.get(level).getDragonPos(id) != null, "unloading did not save the dragon location");
                    DragonSummoning.request(owner, InteractionHand.MAIN_HAND, destination);
                })
                .thenWaitUntil(() -> helper.assertTrue(!crystal.has(IafDataComponents.CRYSTAL_DRAGON_DATA.get()), "unloaded dragon was not summoned; pending=" + pendingInfo() + ", ownerAlive=" + owner.isAlive() + ", source=" + level.getEntity(id) + ", saved=" + DragonPosWorldData.get(level).getDragonPos(id)))
                .thenExecute(() -> {
                    helper.assertTrue(level.getEntity(id) instanceof DragonBaseEntity summoned && summoned.blockPosition().equals(destination), "loaded dragon arrived at the wrong destination");
                    helper.assertTrue(!level.getChunkSource().getForceLoadedChunks().contains(net.minecraft.world.level.ChunkPos.pack(far)), "summon persisted a forced chunk");
                    try {
                        var field = DragonSummoning.class.getDeclaredField("PENDING");
                        field.setAccessible(true);
                        helper.assertTrue(!((java.util.Map<?, ?>) field.get(null)).containsKey(id), "summon retained its pending request");
                    } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                })
                .thenWaitUntil(() -> helper.assertTrue(!level.getChunkSource().hasChunk(far.getX() >> 4, far.getZ() >> 4), "source ticket was not released"))
                .thenSucceed();
    }

    private static Object pendingInfo() {
        try {
            var field = DragonSummoning.class.getDeclaredField("PENDING");
            field.setAccessible(true);
            return field.get(null).toString();
        } catch (Exception e) { return e; }
    }

    private static final class CountingZombie extends net.minecraft.world.entity.monster.zombie.Zombie {
        int hits;
        CountingZombie(net.minecraft.world.level.Level level) { super(EntityType.ZOMBIE, level); }
        @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
            this.hits++;
            return true;
        }
    }

    public static void lightningSelectsEachMobOnce(GameTestHelper helper) {
        var attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        attacker.setPos(helper.absolutePos(POS).getCenter());
        CountingZombie[] targets = new CountingZombie[4];
        for (int i = 0; i < targets.length; i++) {
            targets[i] = new CountingZombie(helper.getLevel());
            targets[i].setPos(helper.absolutePos(POS).getCenter().add(i + 1, 0, 0));
            targets[i].setNoAi(true);
            helper.getLevel().addFreshEntity(targets[i]);
        }
        new com.iafenvoy.iceandfire.item.ability.LightningMultihitAbility().active(new ItemStack(Items.DIAMOND_SWORD), targets[0], attacker);
        helper.assertTrue(targets[0].hits == 0, "chain hit its initial target again");
        for (int i = 1; i < targets.length; i++) helper.assertTrue(targets[i].hits == 1, "chain repeated or skipped a target");
        helper.succeed();
    }

    public static void sceptersChargeTheCorrectStackAndSyncRemoval(GameTestHelper helper) throws Exception {
        var first = helper.makeMockPlayer(GameType.SURVIVAL);
        var second = helper.makeMockPlayer(GameType.SURVIVAL);
        var target = helper.spawnWithNoFreeWill(EntityType.COW, POS);
        first.setPos(target.position().add(0, 0, -3));
        second.setPos(target.position().add(0, 0, -3));
        first.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        second.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        var scepter = IafItems.COCKATRICE_SCEPTER.get();
        ItemStack firstStack = new ItemStack(scepter), secondStack = new ItemStack(scepter);
        first.setItemInHand(InteractionHand.MAIN_HAND, firstStack);
        second.setItemInHand(InteractionHand.MAIN_HAND, secondStack);
        var firstData = com.iafenvoy.iceandfire.data.component.MiscData.get(first);
        firstData.addScepterTarget(target);
        firstData.isDirty();
        first.tickCount = 20;
        scepter.onUseTick(helper.getLevel(), first, firstStack, 100);
        helper.assertTrue(firstStack.getDamageValue() == 1 && secondStack.getDamageValue() == 0, "scepter durability crossed users");
        scepter.releaseUsing(secondStack, helper.getLevel(), second, 100);
        helper.assertTrue(secondStack.getDamageValue() == 0, "another player paid the first user's durability");
        scepter.releaseUsing(firstStack, helper.getLevel(), first, 100);
        helper.assertTrue(firstData.getTargetedByScepters().isEmpty() && firstData.isDirty(), "release did not synchronize target removal");
        helper.succeed();
    }

    public static void mountControlsIgnoreClientCoordinates(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var worm = helper.spawnWithNoFreeWill(IafEntities.DEATH_WORM.get(), POS);
        player.startRiding(worm, true, false);
        var position = worm.position();
        var context = (net.neoforged.neoforge.network.handling.IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(
                IssueRegressionTests.class.getClassLoader(), new Class[]{net.neoforged.neoforge.network.handling.IPayloadContext.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "player" -> player;
                    case "enqueueWork" -> {
                        ((Runnable) arguments[0]).run();
                        yield java.util.concurrent.CompletableFuture.completedFuture(null);
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        com.iafenvoy.iceandfire.network.ServerNetworkHandlers.handleDragonControl(
                new com.iafenvoy.iceandfire.network.payload.DragonControlC2SPayload(worm.getId(), (byte) 1, new BlockPos(29000000, 100, 29000000)), context);
        helper.assertTrue(worm.position().equals(position) && worm.getControlState() == 1, "control packet moved the mount or rejected its rider");
        player.stopRiding();
        com.iafenvoy.iceandfire.network.ServerNetworkHandlers.handleDragonControl(
                new com.iafenvoy.iceandfire.network.payload.DragonControlC2SPayload(worm.getId(), (byte) 2, BlockPos.ZERO), context);
        helper.assertTrue(worm.getControlState() == 1, "non-rider changed the control state");
        helper.succeed();
    }

    public static void offhandGhostSwordUsesTheOffhandStack(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(helper.absolutePos(POS).getCenter());
        ItemStack main = new ItemStack(Items.DIAMOND_PICKAXE), offhand = new ItemStack(IafItems.GHOST_SWORD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, offhand);
        player.swing(InteractionHand.OFF_HAND);
        helper.assertTrue(main.getDamageValue() == 0 && offhand.getDamageValue() == 1, "ghost sword used the wrong hand's durability");
        var shots = helper.getLevel().getEntitiesOfClass(GhostSwordEntity.class,
                new net.minecraft.world.phys.AABB(helper.absolutePos(POS)).inflate(4));
        helper.assertTrue(shots.size() == 1 && com.iafenvoy.iceandfire.util.EntityDataHelper.saveWithoutId(shots.getFirst()).getDoubleOr("damage", 0) > 0, "offhand swing failed to spawn a damaging projectile");
        helper.succeed();
    }

    public static void crystalCanSummonAnOwnedDragonAcrossDimensions(GameTestHelper helper) {
        var level = helper.getLevel();
        var other = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        var owner = new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "dimension-crystal-test"));
        BlockPos source = new BlockPos(0, 100, 0);
        other.getChunkAt(source);
        var dragon = IafEntities.FIRE_DRAGON.get().create(other, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        dragon.setPos(source.getCenter());
        dragon.setNoAi(true);
        dragon.setTame(true, false);
        dragon.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner.getUUID()));
        dragon.setCrystalBound(true);
        other.addFreshEntity(dragon);
        java.util.UUID id = dragon.getUUID();
        ItemStack crystal = new ItemStack(IafItems.SUMMONING_CRYSTAL_FIRE.get());
        CompoundTag data = new CompoundTag(), binding = new CompoundTag();
        binding.put("DragonUUID", net.minecraft.core.UUIDUtil.AUTHLIB_CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, id).getOrThrow());
        data.put("Dragon", binding);
        crystal.set(IafDataComponents.CRYSTAL_DRAGON_DATA.get(), data);
        owner.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        BlockPos destination = helper.absolutePos(POS);
        DragonSummoning.request(owner, InteractionHand.MAIN_HAND, destination);
        helper.succeedWhen(() -> {
            helper.assertTrue(!crystal.has(IafDataComponents.CRYSTAL_DRAGON_DATA.get()), "cross-dimension summon did not complete; pending=" + pendingInfo() + ", ownerAlive=" + owner.isAlive() + ", held=" + (owner.getMainHandItem() == crystal) + ", source=" + other.getEntity(id) + ", saved=" + DragonPosWorldData.get(other).getDragonPos(id) + ", removed=" + dragon.getRemovalReason() + ", alive=" + dragon.isAlive() + ", sourceChunk=" + other.getChunkSource().hasChunk(0, 0));
            helper.assertTrue(level.getEntity(id) instanceof DragonBaseEntity moved && moved.blockPosition().equals(destination)
                    && moved.getOwnerReference() != null && moved.getOwnerReference().matches(owner) && !moved.isBoundToCrystal(), "cross-dimension summon lost position, owner or binding state");
            helper.assertTrue(other.getEntity(id) == null, "cross-dimension summon duplicated the dragon");
        });
    }

    public static void iceEggLoadsEmptyAndLegacyColorsWithoutLosingData(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.EGG_IN_ICE.get());
        var egg = helper.getBlockEntity(POS, EggInIceBlockEntity.class);
        var registry = helper.getLevel().registryAccess();
        var owner = java.util.UUID.randomUUID();
        for (int scenario = 0; scenario < 7; scenario++) {
            egg.type = IafDragonColors.BLUE;
            egg.age = 123;
            egg.ownerUUID = owner;
            var saved = egg.saveWithFullMetadata(registry);
            saved.remove("Color");
            switch (scenario) {
                case 1 -> saved.putByte("Color", (byte) 0);
                case 2 -> saved.putInt("Color", 0);
                case 3 -> saved.putString("Color", "");
                case 4 -> saved.putString("Color", "removed_color");
                case 5 -> saved.putString("Color", "INVALID COLOR!");
                case 6 -> saved.putString("Color", "removed_mod:blue");
            }
            var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                    egg.getBlockPos(), egg.getBlockState(), saved, registry);
            helper.assertTrue(loaded instanceof EggInIceBlockEntity, "invalid color discarded ice egg scenario " + scenario);
            var copy = (EggInIceBlockEntity) loaded;
            helper.assertTrue(copy.type == null && copy.age == 123 && owner.equals(copy.ownerUUID),
                    "invalid color fabricated an egg or lost age/owner in scenario " + scenario);
            var repaired = copy.saveWithFullMetadata(registry);
            helper.assertTrue(!repaired.contains("Color"), "empty ice egg wrote a wrongly typed color");

            saved.remove("OwnerUUID");
            egg.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING, registry, saved));
            helper.assertTrue(egg.type == null && egg.ownerUUID == null,
                    "empty update retained stale color/owner in scenario " + scenario);
        }
        var packet = egg.getUpdatePacket();
        helper.assertTrue(packet != null, "empty egg must still synchronize state clearing");
        var copy = new EggInIceBlockEntity(egg.getBlockPos(), egg.getBlockState());
        copy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registry, packet.getTag()));
        helper.assertTrue(copy.type == null && copy.ownerUUID == null && copy.age == 123,
                "empty egg update packet failed to round-trip");
        helper.succeed();
    }

    public static void iceEggColorsAndOwnersSurviveSaveAndSynchronization(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.EGG_IN_ICE.get());
        var egg = helper.getBlockEntity(POS, EggInIceBlockEntity.class);
        var registry = helper.getLevel().registryAccess();
        var owner = java.util.UUID.randomUUID();
        for (var color : java.util.List.of(IafDragonColors.BLUE, IafDragonColors.WHITE,
                IafDragonColors.SAPPHIRE, IafDragonColors.SILVER)) {
            egg.type = color;
            egg.age = 456;
            egg.ownerUUID = owner;
            var saved = egg.saveWithFullMetadata(registry);
            var loaded = (EggInIceBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                    egg.getBlockPos(), egg.getBlockState(), saved, registry);
            helper.assertTrue(loaded != null && loaded.type == color && loaded.age == 456 && owner.equals(loaded.ownerUUID),
                    "ice egg disk round-trip lost color, age or owner");
            for (var tag : java.util.List.of(egg.getUpdateTag(registry), egg.getUpdatePacket().getTag())) {
                var copy = new EggInIceBlockEntity(egg.getBlockPos(), egg.getBlockState());
                copy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, registry, tag));
                helper.assertTrue(copy.type == color && copy.age == 456 && owner.equals(copy.ownerUUID),
                        "ice egg chunk/packet synchronization lost data");
                tag.putString("Color", "iceandfire:" + color.getName());
                copy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, registry, tag));
                helper.assertTrue(copy.type == color, "namespaced ice egg color failed to load");
            }
        }
        helper.succeed();
    }

    public static void displayBlockEntitiesSendInitialContents(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess();
        helper.setBlock(POS, IafBlocks.PODIUM_OAK.get());
        var podium = helper.getBlockEntity(POS, PodiumBlockEntity.class);
        podium.setItem(0, new ItemStack(Items.DIAMOND, 2));
        var podiumCopy = new PodiumBlockEntity(podium.getBlockPos(), podium.getBlockState());
        podiumCopy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registry, podium.getUpdateTag(registry)));
        helper.assertTrue(podiumCopy.getItem(0).is(Items.DIAMOND) && podiumCopy.getItem(0).getCount() == 2, "podium initial sync lost its item");
        helper.assertTrue(podium.removeItemNoUpdate(0).getCount() == 2 && podium.getItem(0).isEmpty(), "podium extraction retained the returned stack");
        helper.assertTrue(podium.removeItemNoUpdate(0).isEmpty(), "podium extracted the same stack twice");

        helper.setBlock(POS, IafBlocks.LECTERN.get());
        var lectern = helper.getBlockEntity(POS, LecternBlockEntity.class);
        lectern.setItem(0, new ItemStack(IafItems.BESTIARY.get()));
        var lecternCopy = new LecternBlockEntity(lectern.getBlockPos(), lectern.getBlockState());
        lecternCopy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registry, lectern.getUpdateTag(registry)));
        helper.assertTrue(lecternCopy.getItem(0).is(IafItems.BESTIARY.get()), "lectern initial sync lost its book");

        helper.setBlock(POS, IafBlocks.PIXIE_HOUSE_OAK.get());
        var house = helper.getBlockEntity(POS, PixieHouseBlockEntity.class);
        house.hasPixie = true;
        house.pixieType = 3;
        house.pixieItems.set(0, new ItemStack(Items.EMERALD));
        var houseCopy = new PixieHouseBlockEntity(house.getBlockPos(), house.getBlockState());
        houseCopy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registry, house.getUpdateTag(registry)));
        helper.assertTrue(houseCopy.hasPixie && houseCopy.pixieType == 3 && houseCopy.pixieItems.getFirst().is(Items.EMERALD), "house initial sync lost its pixie");

        helper.setBlock(POS, IafBlocks.EGG_IN_ICE.get());
        var egg = helper.getBlockEntity(POS, EggInIceBlockEntity.class);
        egg.type = IafDragonColors.BLUE;
        var eggCopy = new EggInIceBlockEntity(egg.getBlockPos(), egg.getBlockState());
        eggCopy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registry, egg.getUpdateTag(registry)));
        helper.assertTrue(eggCopy.type == egg.type, "ice egg initial sync lost its color");
        helper.succeed();
    }

    public static void forgeInputReconnectsToReplacementCore(GameTestHelper helper) {
        helper.setBlock(POS, IafBlocks.DRAGONFORGE_FIRE_CORE_DISABLED.get());
        helper.setBlock(POS.east(), IafBlocks.DRAGONFORGE_FIRE_INPUT.get());
        var input = helper.getBlockEntity(POS.east(), DragonForgeInputBlockEntity.class);
        var old = helper.getBlockEntity(POS, DragonForgeBlockEntity.class);
        old.setItem(0, new ItemStack(Items.COBBLESTONE));
        input.onHitWithFlame(1);
        helper.assertTrue(old.lastDragonFlameTimer > 0, "input did not connect to the first core");
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, IafBlocks.DRAGONFORGE_FIRE_CORE_DISABLED.get());
        var replacement = helper.getBlockEntity(POS, DragonForgeBlockEntity.class);
        replacement.setItem(0, new ItemStack(Items.COBBLESTONE));
        input.onHitWithFlame(1);
        helper.assertTrue(old != replacement && old.isRemoved() && replacement.lastDragonFlameTimer > 0, "input retained a removed core");
        helper.succeed();
    }

    public static void sheepFollowAndDragonMateGoalsContinue(GameTestHelper helper) throws Exception {
        var sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, POS);
        var cyclops = helper.spawnWithNoFreeWill(IafEntities.CYCLOPS.get(), POS.offset(5, 0, 0));
        var follow = new com.iafenvoy.iceandfire.entity.ai.EntitySheepAIFollowCyclopsGoal(sheep, 1);
        helper.assertTrue(follow.canUse() && follow.canContinueToUse(), "sheep rejected a live cyclops");
        cyclops.discard();
        helper.assertTrue(!follow.canContinueToUse(), "sheep followed a removed cyclops");
        var dragon = helper.spawnWithNoFreeWill(IafEntities.FIRE_DRAGON.get(), POS);
        var mate = helper.spawnWithNoFreeWill(IafEntities.FIRE_DRAGON.get(), POS.offset(2, 0, 0));
        dragon.setAgeInDays(100);
        mate.setAgeInDays(100);
        dragon.setGender(true);
        mate.setGender(false);
        dragon.setInLove(null);
        mate.setInLove(null);
        var goal = new com.iafenvoy.iceandfire.entity.ai.DragonAIMateGoal(dragon, 1);
        helper.assertTrue(goal.canUse() && goal.canContinueToUse(), "dragon mate goal failed its continuation contract");
        mate.resetLove();
        helper.assertTrue(!goal.canContinueToUse(), "dragon mate goal retained a mate no longer in love");
        helper.succeed();
    }

    public static void sirenDaylightFollowsTargetTimeline(GameTestHelper helper) {
        var level = helper.getLevel();
        var clock = level.dimensionType().defaultClock().orElseThrow();
        long original = level.getServer().clockManager().getTotalTicks(clock);
        try {
            for (int time : new int[]{1000, 6000, 13000, 18000}) {
                level.getServer().clockManager().setTotalTicks(clock, time);
                level.environmentAttributes().invalidateTickCache();
                boolean day = com.iafenvoy.iceandfire.world.siren.SirenDaylight.isDay(level, helper.absolutePos(POS));
                helper.assertTrue(day == (time < 12000), "wrong siren daylight at clock " + time);
            }
        } finally {
            level.getServer().clockManager().setTotalTicks(clock, original);
            level.environmentAttributes().invalidateTickCache();
        }
        helper.succeed();
    }
}
