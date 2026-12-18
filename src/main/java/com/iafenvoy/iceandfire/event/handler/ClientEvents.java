package com.iafenvoy.iceandfire.event.handler;

import com.iafenvoy.iceandfire.compat.IafClientCompat;
import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.iceandfire.entity.util.ICustomMoveController;
import com.iafenvoy.iceandfire.network.payload.DragonControlC2SPayload;
import com.iafenvoy.iceandfire.registry.IafKeyMappings;
import com.iafenvoy.iceandfire.render.entity.feature.DragonRiderFeatureRenderer;
import com.iafenvoy.iceandfire.render.misc.LightningBoltData;
import com.iafenvoy.iceandfire.render.misc.LightningRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.concurrent.CopyOnWriteArrayList;

@EventBusSubscriber(Dist.CLIENT)
public final class ClientEvents {
    private static final float MIN_DISTANCE = 2F;
    private static float cameraDistance = 4F;
    public static final CopyOnWriteArrayList<Tuple<Vec3, Vec3>> LIGHTNINGS = new CopyOnWriteArrayList<>();

    private static float maxDistance(DragonBaseEntity dragon) {
        return Math.max(12F, dragon.getRenderSize() * 5F / 3F);
    }

    @SubscribeEvent
    public static void onCameraSetup(CalculateDetachedCameraDistanceEvent event) {
        Player player = Minecraft.getInstance().player;
        if (player != null && player.getVehicle() instanceof DragonBaseEntity dragon)
            event.setDistance(Math.min(cameraDistance, maxDistance(dragon)));
    }

    @SubscribeEvent
    public static void onCameraHint(RenderGuiLayerEvent.Pre event) {
        if (!VanillaGuiLayers.OVERLAY_MESSAGE.equals(event.getName()) || !IafKeyMappings.DRAGON_CHANGE_VIEW.isDown()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || !(mc.player.getVehicle() instanceof DragonBaseEntity dragon)) return;

        // Replace only this frame's action bar, preserving any pending vanilla message.
        event.setCanceled(true);
        var gui = event.getGuiGraphics();
        int center = gui.guiWidth() / 2;
        int y = gui.guiHeight() - 72;
        if (mc.options.getCameraType().isFirstPerson()) {
            gui.centeredText(mc.font, Component.translatable("message.iceandfire.dragon_camera.third_person",
                    mc.options.keyTogglePerspective.getTranslatedKeyMessage()), center, y, 0xFFFFFFFF);
        } else {
            gui.centeredText(mc.font, Component.translatable("message.iceandfire.dragon_camera.hint",
                    IafKeyMappings.DRAGON_CHANGE_VIEW.getTranslatedKeyMessage()), center, y - 11, 0xFFFFFFFF);
            gui.centeredText(mc.font, Component.translatable("message.iceandfire.dragon_camera.distance",
                    Math.round(Math.min(cameraDistance, maxDistance(dragon)) * 10F) / 10F), center, y, 0xFFFFFFFF);
        }
    }

    @SubscribeEvent
    public static void onCameraScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || !(mc.player.getVehicle() instanceof DragonBaseEntity dragon)
                || !IafKeyMappings.DRAGON_CHANGE_VIEW.isDown() || event.getScrollDeltaY() == 0) return;
        event.setCanceled(true);
        if (mc.options.getCameraType().isFirstPerson()) return;
        float max = maxDistance(dragon);
        float step = Math.max(0.5F, max / 32F);
        cameraDistance = Mth.clamp(Math.min(cameraDistance, max) - (float) event.getScrollDeltaY() * step, MIN_DISTANCE, max);
    }

    @SubscribeEvent
    public static void onLivingUpdate(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (entity instanceof ICustomMoveController moveController) {
            if (entity.getVehicle() != null && entity.getVehicle() == mc.player) {
                byte previousState = moveController.getControlState();
                moveController.dismount(mc.options.keyShift.isDown());
                byte controlState = moveController.getControlState();
                if (controlState != previousState)
                    ClientPacketDistributor.sendToServer(new DragonControlC2SPayload(entity.getId(), controlState, entity.blockPosition()));
            }
        }
        if (entity instanceof Player player && player == Minecraft.getInstance().player && player.getVehicle() instanceof ICustomMoveController controller) {
            Entity vehicle = player.getVehicle();
            byte previousState = controller.getControlState();
            controller.up(mc.options.keyJump.isDown());
            controller.down(IafKeyMappings.DRAGON_DOWN.isDown());
            controller.attack(IafKeyMappings.DRAGON_STRIKE.isDown());
            controller.dismount(mc.options.keyShift.isDown());
            controller.strike(IafKeyMappings.DRAGON_BREATH.isDown());
            byte controlState = controller.getControlState();
            if (controlState != previousState)
                ClientPacketDistributor.sendToServer(new DragonControlC2SPayload(vehicle.getId(), controlState, vehicle.blockPosition()));
        }
    }

    @SubscribeEvent
    public static void disablePlayerRenderWhenNeed(RenderPlayerEvent.Pre<?> event) {
        if (Minecraft.getInstance().level == null) return;
        Entity entity = Minecraft.getInstance().level.getEntity(event.getRenderState().id);
        if (!(entity instanceof Player player) || !(player.getVehicle() instanceof DragonBaseEntity)) return;
        if (player instanceof LocalPlayer && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            event.setCanceled(true);
            return;
        }
        // Sodium skips the nested extract/submit used by DragonRiderFeatureRenderer, so
        // cancelling here would make the rider vanish. Leave vanilla/Sodium passenger rendering.
        if (IafClientCompat.isSodiumLoaded()) return;
        if (player instanceof LocalPlayer && !DragonRiderFeatureRenderer.RENDERING_RIDERS.contains(player))
            event.setCanceled(true);
        if (player instanceof RemotePlayer && !DragonRiderFeatureRenderer.RENDERING_RIDERS.contains(player))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void submitLightningBolts(SubmitCustomGeometryEvent event) {
        // 26.1 submits custom geometry before renderSolidFeatures/endBatch.
        // AfterOpaqueFeatures + bufferSource is after that flush, so bolts never appear.
        if (LIGHTNINGS.isEmpty() && !LIGHTNING_RENDERER.hasBolts()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) return;
        float partialTicks = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        Vec3 cameraPos = event.getLevelRenderState().cameraRenderState.pos;
        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        for (Tuple<Vec3, Vec3> pair : LIGHTNINGS) {
            LightningBoltData bolt = new LightningBoltData(LightningBoltData.BoltRenderInfo.ELECTRICITY, pair.getA(), pair.getB(), 4)
                    .size(0.05F)
                    .lifespan(10)
                    .fade(LightningBoltData.FadeFunction.fade(0.1F))
                    .spawn(LightningBoltData.SpawnFunction.NO_DELAY);
            LIGHTNING_RENDERER.update(null, bolt, partialTicks);
        }
        LIGHTNINGS.clear();
        LIGHTNING_RENDERER.submit(partialTicks, poseStack, event.getSubmitNodeCollector(), 0xF000F0);
        poseStack.popPose();
    }

    private static final LightningRenderer LIGHTNING_RENDERER = new LightningRenderer();
}
