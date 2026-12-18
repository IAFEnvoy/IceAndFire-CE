package com.iafenvoy.iceandfire.event.handler;

import com.iafenvoy.iceandfire.data.component.ChainData;
import com.iafenvoy.iceandfire.data.component.MiscData;
import com.iafenvoy.iceandfire.entity.DragonBaseEntity;
import com.iafenvoy.iceandfire.entity.util.ICustomMoveController;
import com.iafenvoy.iceandfire.network.payload.DragonControlC2SPayload;
import com.iafenvoy.iceandfire.registry.IafEntities;
import com.iafenvoy.iceandfire.registry.IafKeyMappings;
import com.iafenvoy.iceandfire.registry.IafMobEffects;
import com.iafenvoy.iceandfire.render.entity.StoneStatueEntityRenderer;
import com.iafenvoy.iceandfire.render.entity.feature.DragonRiderFeatureRenderer;
import com.iafenvoy.iceandfire.render.misc.ChainRenderer;
import com.iafenvoy.iceandfire.render.misc.CockatriceBeamRenderer;
import com.iafenvoy.iceandfire.render.misc.FrozenStateRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(Dist.CLIENT)
public final class ClientEvents {
    private static final float MIN_DISTANCE = 2F;
    private static float cameraDistance = 4F;
    public static final CopyOnWriteArrayList<Tuple<Vec3, Vec3>> LIGHTNINGS = new CopyOnWriteArrayList<>();

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            var renderer = Minecraft.getInstance().getEntityRenderDispatcher().renderers.get(IafEntities.STONE_STATUE.get());
            if (renderer instanceof StoneStatueEntityRenderer statues)
                statues.clearEntityCache();
        }
    }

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
            gui.drawCenteredString(mc.font, Component.translatable("message.iceandfire.dragon_camera.third_person",
                    mc.options.keyTogglePerspective.getTranslatedKeyMessage()), center, y, 0xFFFFFF);
        } else {
            gui.drawCenteredString(mc.font, Component.translatable("message.iceandfire.dragon_camera.hint",
                    IafKeyMappings.DRAGON_CHANGE_VIEW.getTranslatedKeyMessage()), center, y - 11, 0xFFFFFF);
            gui.drawCenteredString(mc.font, Component.translatable("message.iceandfire.dragon_camera.distance",
                    Math.round(Math.min(cameraDistance, maxDistance(dragon)) * 10F) / 10F), center, y, 0xFFFFFF);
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
                    PacketDistributor.sendToServer(new DragonControlC2SPayload(entity.getId(), controlState, entity.blockPosition()));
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
                PacketDistributor.sendToServer(new DragonControlC2SPayload(vehicle.getId(), controlState, vehicle.blockPosition()));
        }
    }

    @SubscribeEvent
    public static void onPostRenderLiving(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        float partialRenderTick = event.getPartialTick();
        PoseStack matrixStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();

        MiscData miscData = MiscData.get(entity);
        ClientLevel world = Minecraft.getInstance().level;
        if (world == null) return;
        miscData.checkScepterTarget(world.entityStorage.getEntityGetter()::get);
        //Cockatrice Beam
        for (Entity target : miscData.getTargetedByScepters().stream().filter(Objects::nonNull).map(x -> world.entityStorage.getEntityGetter().get(x)).filter(Objects::nonNull).toList())
            CockatriceBeamRenderer.render(entity, target, matrixStack, buffers, partialRenderTick);
        //Frozen
        MobEffectInstance effect = entity.getEffect(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(IafMobEffects.FROZEN.get()));
        if (effect != null) FrozenStateRenderer.render(entity, matrixStack, buffers, light, effect.getDuration());
        //Chain
        ChainData chainData = ChainData.get(entity);
        ChainRenderer.render(entity, matrixStack, buffers, light, chainData.getChainedTo());
    }

    @SubscribeEvent
    public static void disablePlayerRenderWhenNeed(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (player.getVehicle() instanceof DragonBaseEntity && player instanceof LocalPlayer && (Minecraft.getInstance().options.getCameraType().isFirstPerson() || !DragonRiderFeatureRenderer.RENDERING_RIDERS.contains(player)))
            event.setCanceled(true);
        if (player instanceof RemotePlayer && player.getVehicle() instanceof DragonBaseEntity && !DragonRiderFeatureRenderer.RENDERING_RIDERS.contains(player))
            event.setCanceled(true);
    }
}
