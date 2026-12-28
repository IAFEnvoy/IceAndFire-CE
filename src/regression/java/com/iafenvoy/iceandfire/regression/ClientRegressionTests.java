package com.iafenvoy.iceandfire.regression;

import com.iafenvoy.iceandfire.render.entity.LegacyMobRenderer.ModelPose;
import com.iafenvoy.iceandfire.render.model.*;
import com.iafenvoy.iceandfire.registry.IafEntities;
import com.iafenvoy.iceandfire.registry.IafRenderers;
import com.iafenvoy.iceandfire.render.entity.DragonSkullEntityRenderer;
import com.iafenvoy.iceandfire.render.model.animator.FireDragonTabulaModelAnimator;
import com.iafenvoy.iceandfire.render.model.animator.SeaSerpentTabulaModelAnimator;
import com.iafenvoy.iceandfire.render.model.util.DragonPoses;
import com.iafenvoy.iceandfire.render.model.util.SeaSerpentAnimations;
import com.iafenvoy.uranus.client.model.TabulaModel;
import net.minecraft.world.entity.EntitySpawnReason;
import com.iafenvoy.uranus.client.model.AdvancedEntityModel;
import com.iafenvoy.uranus.client.model.AdvancedModelBox;
import com.iafenvoy.uranus.client.model.util.HideableModelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Runs only in the opt-in, isolated development client; never included in the release jar. */
@EventBusSubscriber(modid = "iceandfire", value = Dist.CLIENT)
public final class ClientRegressionTests {
    private static int ticks;
    private static boolean finished;
    private static boolean opening;
    private static int worldTicks;
    private static java.util.concurrent.CompletableFuture<?> reload;
    private static Object previousSkull;
    private static Object previousDragon;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        if (!Boolean.getBoolean("iceandfire.auditClientRegression")) return;
        Minecraft client = Minecraft.getInstance();
        if (++ticks > 1800) throw new AssertionError("Timed out opening client regression world");
        if (finished) {
            client.stop();
            return;
        }
        if (client.getOverlay() != null || ticks < 20) return;
        if (!opening) {
            if (client.screen == null) return;
            opening = true;
            client.options.pauseOnLostFocus = false;
            // 26.1 binds item components when loading a world's data packs, not at the title screen.
            client.createWorldOpenFlows().createFreshLevel("armor-regression-" + System.currentTimeMillis(),
                    new LevelSettings("Armor regression", GameType.CREATIVE,
                            LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(273, false, false),
                    registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), client.screen);
            return;
        }
        if (client.level == null || client.player == null || ++worldTicks < 20) return;
        if (reload == null) {
            previousSkull = skullModel(client, IafRenderers.FIRE_DRAGON);
            previousDragon = dragonModel(client);
            reload = client.reloadResourcePacks();
            return;
        }
        if (!reload.isDone()) return;
        reload.join();
        finished = true;
        List<String> passed = new ArrayList<>();
        try {
            tabulaCaches(client, passed);
            DreadKnightModel knight = new DreadKnightModel(0);
            deferredPose("knight_nested_cloak", knight, knight.cloak, passed);
            deferredPose("egg", new DragonEggModel(), null, passed);
            deferredPose("hydra_head", new HydraHeadModel(0), null, passed);
            deferredPose("pixie", new PixieModel(), null, passed);
            deferredPose("gauntlet", new DeathWormGauntletModel(), null, passed);
            ArmorModelRegression.run(passed);
            String result = "{\"passed\":" + passed.size() + ",\"failed\":0,\"checks\":\"" + String.join(",", passed)
                    + "\",\"world\":\"loaded\"}";
            Files.writeString(client.gameDirectory.toPath().resolve("client-regression-result.json"), result);
            System.out.println("IAF CLIENT REGRESSION: all " + passed.size() + " geometry/model tests passed");
        } catch (Throwable failure) {
            Files.writeString(client.gameDirectory.toPath().resolve("client-regression-result.json"),
                    "{\"failed\":1,\"completed\":" + passed.size() + "}");
            throw new AssertionError("Client regression failed after " + passed, failure);
        }
    }

    private static Object dragonModel(Minecraft client) {
        var dragon = IafEntities.FIRE_DRAGON.get().create(client.level, EntitySpawnReason.COMMAND);
        var renderer = client.getEntityRenderDispatcher().getRenderer(dragon);
        return ((com.iafenvoy.iceandfire.render.entity.LegacyMobRenderer<?, ?>) renderer).getLegacyModel();
    }

    private static TabulaModel<?> skullModel(Minecraft client, Identifier id) throws Exception {
        var skull = IafEntities.DRAGON_SKULL.get().create(client.level, EntitySpawnReason.COMMAND);
        var renderer = client.getEntityRenderDispatcher().getRenderer(skull);
        var lookup = DragonSkullEntityRenderer.class.getDeclaredMethod("getTabulaModel", Identifier.class);
        lookup.setAccessible(true);
        return (TabulaModel<?>) lookup.invoke(renderer, id);
    }

    private static void tabulaCaches(Minecraft client, List<String> passed) throws Exception {
        var fire = skullModel(client, IafRenderers.FIRE_DRAGON);
        var ice = skullModel(client, IafRenderers.ICE_DRAGON);
        var dragon = dragonModel(client);
        if (previousSkull == null || previousDragon == null || fire == previousSkull || dragon == previousDragon
                || dragon == null || dragon != dragonModel(client) || dragon == fire)
            throw new AssertionError("Unexpected model lifetime across resource reload");
        passed.add("tabula_reload");
        if (fire == null || ice == null || fire != skullModel(client, IafRenderers.FIRE_DRAGON) || fire == ice)
            throw new AssertionError("Skull model cache must be keyed by model ID");
        deferredPose("dragon_skull", fire, fire.getCube("Head"), passed);

        class DragonProbe extends FireDragonTabulaModelAnimator {
            boolean reusesBase() {
                return this.baseModel != null && this.getModel(DragonPoses.GROUND_POSE) == this.baseModel;
            }
        }
        if (!new DragonProbe().reusesBase()) throw new AssertionError("Duplicate dragon base pose");
        passed.add("dragon_base_pose");

        var resolve = SeaSerpentTabulaModelAnimator.class.getDeclaredMethod("resolve", SeaSerpentAnimations.class);
        resolve.setAccessible(true);
        var first = new SeaSerpentTabulaModelAnimator();
        var second = new SeaSerpentTabulaModelAnimator();
        for (var pose : List.of(SeaSerpentAnimations.SWIM1, SeaSerpentAnimations.JUMPING2,
                SeaSerpentAnimations.BITE1, SeaSerpentAnimations.ROAR1)) {
            var model = resolve.invoke(first, pose);
            if (model == null || model != resolve.invoke(first, pose) || model == resolve.invoke(second, pose))
                throw new AssertionError("Unexpected serpent pose lifetime: " + pose);
        }
        passed.add("serpent_pose_cache");
    }

    private static void deferredPose(String name, AdvancedEntityModel<?> model, AdvancedModelBox nested, List<String> passed) {
        AdvancedModelBox part = nested == null ? model.getAllParts().iterator().next() : nested;
        List<SubmitNodeCollector.CustomGeometryRenderer> queue = new ArrayList<>();
        SubmitNodeCollector collector = (SubmitNodeCollector) Proxy.newProxyInstance(
                SubmitNodeCollector.class.getClassLoader(), new Class<?>[]{SubmitNodeCollector.class}, (proxy, method, args) -> {
                    if (method.getName().equals("submitCustomGeometry")) {
                        queue.add((SubmitNodeCollector.CustomGeometryRenderer) args[2]);
                        return null;
                    }
                    throw new AssertionError("Unexpected collector method " + method);
                });
        for (int i = 0; i < 4; i++) {
            int index = i;
            mutate(part, i);
            ModelPose.submit(collector, new PoseStack(), RenderTypes.entityCutout(Identifier.withDefaultNamespace("textures/misc/white.png")),
                    model, (pose, buffer) -> {
                        assertPose(part, index, name);
                        int[] vertices = {0};
                        VertexConsumer sink = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                                    if (method.getName().equals("addVertex")) vertices[0]++;
                                    return method.getReturnType() == VertexConsumer.class ? proxy : null;
                                });
                        // Verify restored model state is consumable by the real target-version mesh path.
                        part.showModel = true;
                        if (part instanceof HideableModelRenderer hideable) hideable.invisible = false;
                        model.renderToBuffer(new PoseStack(), sink, 0xF000F0, 0, -1);
                        if (vertices[0] == 0) throw new AssertionError(name + " emitted no vertices");
                    });
        }
        // Render-type batching can reorder callbacks. Check both directions and repeated application.
        for (int i = queue.size() - 1; i >= 0; i--) queue.get(i).render(new PoseStack().last(), null);
        for (var geometry : queue) geometry.render(new PoseStack().last(), null);
        passed.add(name);
    }

    private static void mutate(AdvancedModelBox part, int index) {
        part.rotationPointX = index + 1;
        part.rotationPointY = index + 2;
        part.rotationPointZ = index + 3;
        part.rotateAngleX = index + 4;
        part.rotateAngleY = index + 5;
        part.rotateAngleZ = index + 6;
        part.scaleX = index + 7;
        part.scaleY = index + 8;
        part.scaleZ = index + 9;
        part.offsetX = index + 10;
        part.offsetY = index + 11;
        part.offsetZ = index + 12;
        part.showModel = (index & 1) == 0;
        part.scaleChildren = (index & 1) != 0;
        if (part instanceof HideableModelRenderer hideable) hideable.invisible = index > 1;
    }

    private static void assertPose(AdvancedModelBox part, int index, String name) {
        boolean valid = part.rotationPointX == index + 1 && part.rotationPointY == index + 2 && part.rotationPointZ == index + 3
                && part.rotateAngleX == index + 4 && part.rotateAngleY == index + 5 && part.rotateAngleZ == index + 6
                && part.scaleX == index + 7 && part.scaleY == index + 8 && part.scaleZ == index + 9
                && part.offsetX == index + 10 && part.offsetY == index + 11 && part.offsetZ == index + 12
                && part.showModel == ((index & 1) == 0) && part.scaleChildren == ((index & 1) != 0);
        if (part instanceof HideableModelRenderer hideable) valid &= hideable.invisible == (index > 1);
        if (!valid) throw new AssertionError(name + " read another submission's pose or visibility at " + index);
    }
}
