package com.iafenvoy.iceandfire.event;

import com.iafenvoy.iceandfire.StaticVariables;
import com.iafenvoy.iceandfire.client.FlightStaminaOverlay;
import com.iafenvoy.iceandfire.config.IafClientConfig;
import com.iafenvoy.iceandfire.data.component.IafEntityData;
import com.iafenvoy.iceandfire.entity.EntityDragonBase;
import com.iafenvoy.iceandfire.entity.util.ICustomMoveController;
import com.iafenvoy.iceandfire.particle.CockatriceBeamRender;
import com.iafenvoy.iceandfire.registry.IafKeybindings;
import com.iafenvoy.iceandfire.registry.IafParticles;
import com.iafenvoy.iceandfire.render.block.RenderFrozenState;
import com.iafenvoy.iceandfire.render.entity.RenderChain;
import com.iafenvoy.uranus.network.PacketBufferUtils;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.networking.NetworkManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Pair;
import net.minecraft.util.math.Vec3d;

import java.util.concurrent.CopyOnWriteArrayList;

@Environment(EnvType.CLIENT)
public class ClientEvents {
    private static final Identifier SIREN_SHADER = Identifier.of("iceandfire", "shaders/post/siren.json");
    private static final float MIN_DISTANCE = 2F;
    private static float cameraDistance = 4F;
    public static final CopyOnWriteArrayList<Pair<Vec3d, Vec3d>> LIGHTNINGS = new CopyOnWriteArrayList<>();

    /*
     * Flight rework: registers the shared flight stamina bar. Called from IceAndFireClient.process() so the listener is
     * in place before the first HUD frame (the bar itself only draws for mounts that have the stamina system enabled).
     */
    public static void registerFlightStaminaOverlay() {
        ClientGuiEvent.RENDER_HUD.register(new FlightStaminaOverlay());
        ClientGuiEvent.RENDER_HUD.register((gui, tickDelta) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.options.hudHidden || !isAdjustingCamera(mc)) return;
            int x = mc.getWindow().getScaledWidth() / 2;
            int y = mc.getWindow().getScaledHeight() - 72;
            if (mc.options.getPerspective().isFirstPerson()) {
                gui.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("message.iceandfire.dragon_camera.third_person",
                        mc.options.togglePerspectiveKey.getBoundKeyLocalizedText()), x, y, 0xFFFFFF);
            } else {
                gui.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("message.iceandfire.dragon_camera.hint",
                        IafKeybindings.DRAGON_CHANGE_VIEW.getBoundKeyLocalizedText()), x, y - 11, 0xFFFFFF);
                gui.drawCenteredTextWithShadow(mc.textRenderer, Text.translatable("message.iceandfire.dragon_camera.distance",
                        Math.round(dragonCameraDistance(4) * 10) / 10F), x, y, 0xFFFFFF);
            }
        });
    }

    private static boolean isAdjustingCamera(MinecraftClient mc) {
        return mc.currentScreen == null && mc.player != null && mc.player.getVehicle() instanceof EntityDragonBase
                && IafKeybindings.DRAGON_CHANGE_VIEW.isPressed();
    }

    private static float maxDistance(EntityDragonBase dragon) {
        return Math.max(12F, dragon.getRenderSize() * 5F / 3F);
    }

    public static double dragonCameraDistance(double original) {
        PlayerEntity player = MinecraftClient.getInstance().player;
        return player != null && player.getVehicle() instanceof EntityDragonBase dragon
                ? Math.min(cameraDistance, maxDistance(dragon)) : original;
    }

    public static boolean scrollDragonCamera(long window, double delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (window != mc.getWindow().getHandle() || delta == 0 || !isAdjustingCamera(mc)) return false;
        if (!mc.options.getPerspective().isFirstPerson()) {
            float max = maxDistance((EntityDragonBase) mc.player.getVehicle());
            float step = Math.max(0.5F, max / 32F);
            cameraDistance = MathHelper.clamp(Math.min(cameraDistance, max) - (float) delta * step, MIN_DISTANCE, max);
        }
        return true;
    }

    public static EventResult onEntityInteract(PlayerEntity player, Entity entity, Hand hand) {
        // Hook multipart
        // Let vanilla send the actual part ID; the server validates its parent and reach.
        return EventResult.pass();
    }

    public static void onLivingUpdate(LivingEntity entity) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (entity instanceof ICustomMoveController moveController) {
            if (entity.getVehicle() != null && entity.getVehicle() == mc.player) {
                byte previousState = moveController.getControlState();
                moveController.dismount(mc.options.sneakKey.isPressed());
                byte controlState = moveController.getControlState();
                if (controlState != previousState) {
                    PacketByteBuf buf = PacketBufferUtils.create();
                    buf.writeInt(entity.getId()).writeByte(controlState);
                    buf.writeBlockPos(entity.getBlockPos());
                    NetworkManager.sendToServer(StaticVariables.DRAGON_CONTROL, buf);
                }
            }
        }
        if (entity instanceof PlayerEntity player && player.getWorld().isClient) {
            if (player.getVehicle() instanceof ICustomMoveController controller) {
                Entity vehicle = player.getVehicle();
                byte previousState = controller.getControlState();
                controller.up(mc.options.jumpKey.isPressed());
                controller.down(IafKeybindings.DRAGON_DOWN.isPressed());
                controller.attack(IafKeybindings.DRAGON_STRIKE.isPressed());
                controller.dismount(mc.options.sneakKey.isPressed());
                controller.strike(IafKeybindings.DRAGON_BREATH.isPressed());
                byte controlState = controller.getControlState();
                if (controlState != previousState) {
                    PacketByteBuf buf = PacketBufferUtils.create();
                    buf.writeInt(vehicle.getId()).writeByte(controlState);
                    buf.writeBlockPos(vehicle.getBlockPos());
                    NetworkManager.sendToServer(StaticVariables.DRAGON_CONTROL, buf);
                }
            }
            GameRenderer renderer = MinecraftClient.getInstance().gameRenderer;
            IafEntityData data = IafEntityData.get(player);
            if (IafClientConfig.INSTANCE.sirenShader.getValue() && data.sirenData.charmedBy == null && renderer.getPostProcessor() != null)
                if (SIREN_SHADER.toString().equals(renderer.getPostProcessor().getName()))
                    renderer.disablePostProcessor();
            if (data.sirenData.charmedBy == null) return;
            if (IafClientConfig.INSTANCE.sirenShader.getValue() && !data.sirenData.isCharmed && renderer.getPostProcessor() != null && SIREN_SHADER.toString().equals(renderer.getPostProcessor().getName()))
                renderer.disablePostProcessor();
            if (data.sirenData.isCharmed) {
                if (entity.getRandom().nextInt(40) == 0)
                    entity.getWorld().addParticle(IafParticles.SIREN_APPEARANCE.get(), player.getX(), player.getY(), player.getZ(), data.sirenData.charmedBy.getHairColor(), 0, 0);
                if (IafClientConfig.INSTANCE.sirenShader.getValue() && renderer.getPostProcessor() == null)
                    renderer.loadPostProcessor(SIREN_SHADER);
            }
        }
    }

    public static void onPostRenderLiving(LivingEntity entity, float partialRenderTick, MatrixStack matrixStack, VertexConsumerProvider buffers, int light) {
        IafEntityData data = IafEntityData.get(entity);
        data.miscData.checkScepterTarget();
        for (LivingEntity target : data.miscData.getTargetedByScepter())
            CockatriceBeamRender.render(entity, target, matrixStack, buffers, partialRenderTick);
        if (data.frozenData.isFrozen)
            RenderFrozenState.render(entity, matrixStack, buffers, light, data.frozenData.frozenTicks);
        RenderChain.render(entity, matrixStack, buffers, light, data.chainData.getChainedTo());
    }
}
