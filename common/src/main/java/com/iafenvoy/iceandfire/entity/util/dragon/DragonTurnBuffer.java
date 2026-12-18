package com.iafenvoy.iceandfire.entity.util.dragon;

import net.minecraft.util.math.MathHelper;

/** Client-side body rotation and local yaw offsets from tail base to tip. */
public final class DragonTurnBuffer {
    private static final float[] FOLLOW = {0.52F, 0.47F, 0.42F, 0.37F};
    private static final float MAX_TURN_PER_TICK = 18F;
    private static final float MAX_BEND = 22F;
    private final float[] previous = new float[FOLLOW.length];
    private final float[] bend = new float[FOLLOW.length];
    private float previousYaw;
    private float yaw = Float.NaN;

    public float bodyYaw(float partialTick, float fallback) {
        return Float.isNaN(yaw) ? fallback : MathHelper.lerp(partialTick, previousYaw, yaw);
    }

    public void tick(float bodyYaw, boolean fixedPose, boolean tailAttack) {
        if (Float.isNaN(yaw) || fixedPose) yaw = bodyYaw;
        previousYaw = yaw;
        // Follow the shortest arc without changing the entity's actual movement or aim.
        float delta = MathHelper.wrapDegrees(bodyYaw - yaw);
        yaw += MathHelper.clamp(delta * 0.4F, -24F, 24F);
        // Model yaw is mirrored by the living entity renderer's negative X scale.
        float turn = previousYaw - yaw;
        // A sudden heading correction should not snap all four joints to their limits.
        turn = MathHelper.clamp(turn, -MAX_TURN_PER_TICK, MAX_TURN_PER_TICK);
        for (int i = 0; i < bend.length; i++) {
            previous[i] = bend[i];
            float lag = bend[i] + turn;
            bend[i] = fixedPose || tailAttack ? bend[i] * 0.5F
                    : MathHelper.clamp(lag * (1 - FOLLOW[i]), -MAX_BEND, MAX_BEND);
            // Only the rotation actually made by this joint reaches the next one.
            turn = lag - bend[i];
        }
    }

    public float bendRadians(int joint, float partialTick) {
        return MathHelper.lerp(partialTick, previous[joint], bend[joint]) * ((float) Math.PI / 180F);
    }
}
