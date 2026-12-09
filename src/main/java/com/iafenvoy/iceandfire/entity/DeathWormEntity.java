package com.iafenvoy.iceandfire.entity;

import com.iafenvoy.iceandfire.IceAndFire;
import com.iafenvoy.iceandfire.config.IafCommonConfig;
import com.iafenvoy.iceandfire.entity.ai.*;
import com.iafenvoy.iceandfire.entity.pathfinding.DeathWormLandNavigation;
import com.iafenvoy.iceandfire.entity.pathfinding.DeathWormSandNavigation;
import com.iafenvoy.iceandfire.entity.util.*;
import com.iafenvoy.iceandfire.entity.util.dragon.DragonUtils;
import com.iafenvoy.iceandfire.event.GriefBreakBlockEvent;
import com.iafenvoy.iceandfire.registry.IafSounds;
import com.iafenvoy.uranus.animation.Animation;
import com.iafenvoy.uranus.animation.AnimationHandler;
import com.iafenvoy.uranus.animation.IAnimatedEntity;
import com.iafenvoy.uranus.object.entity.collision.ICustomCollisions;
import com.iafenvoy.uranus.util.RandomHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;

@SuppressWarnings("ALL")
public class DeathWormEntity extends TamableAnimal implements ISyncMount, ICustomCollisions, BlacklistedFromStatues, IAnimatedEntity, IVillagerFear, IAnimalFear, IGroundMount, IHasCustomizableAttributes, ICustomMoveController {
    public static final Identifier TAN_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_tan");
    public static final Identifier WHITE_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_white");
    public static final Identifier RED_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_red");
    public static final Identifier TAN_GIANT_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_tan_giant");
    public static final Identifier WHITE_GIANT_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_white_giant");
    public static final Identifier RED_GIANT_LOOT = Identifier.fromNamespaceAndPath(IceAndFire.MOD_ID, "entities/deathworm_red_giant");
    public static final Animation ANIMATION_BITE = Animation.create(10);
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> JUMP_TICKS = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> CONTROL_STATE = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> WORM_AGE = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> HOME = SynchedEntityData.defineId(DeathWormEntity.class, EntityDataSerializers.BLOCK_POS);
    private final LookControl lookHelper;
    public ChainBuffer tail_buffer;
    public float jumpProgress;
    public float prevJumpProgress;
    public DeathwormAITargetItemsGoal<?> targetItemsGoal;
    private int animationTick;
    private boolean willExplode = false;
    private int ticksTillExplosion = 60;
    private Animation currentAnimation;
    private final SlowPartEntity<DeathWormEntity>[] segments = new SlowPartEntity[7];
    private boolean isSandNavigator;
    private int growthCounter = 0;
    private Player thrower;

    public DeathWormEntity(EntityType<DeathWormEntity> type, Level worldIn) {
        super(type, worldIn);
        this.setPathfindingMalus(PathType.OPEN, 2.0f); // FIXME :: Death worms are trying to go upwards -> figure out why (or if this really helps)
        this.setPathfindingMalus(PathType.WATER, 4.0f);
        this.setPathfindingMalus(PathType.WATER_BORDER, 4.0f);
        this.lookHelper = new IAFLookControl(this);
        if (worldIn.isClientSide()) {
            this.tail_buffer = new ChainBuffer();
        }
        this.switchNavigator(false);
        this.onUpdateParts();
        this.setId(MultipartPartEntity.reserveParentId(this.getParts().length));
    }

    public static AttributeSupplier.Builder bakeAttributes() {
        return Mob.createMobAttributes()
                //HEALTH
                .add(Attributes.MAX_HEALTH, IafCommonConfig.INSTANCE.deathworm.maxHealth.getValue())
                //SPEED
                .add(Attributes.MOVEMENT_SPEED, 0.15D)
                //ATTACK
                .add(Attributes.ATTACK_DAMAGE, IafCommonConfig.INSTANCE.deathworm.attackDamage.getValue())
                //FOLLOW RANGE
                .add(Attributes.FOLLOW_RANGE, IafCommonConfig.INSTANCE.deathworm.targetSearchLength.getValue())
                //ARMOR
                .add(Attributes.ARMOR, 3)
                .add(Attributes.STEP_HEIGHT, 1);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new EntityGroundAIRideGoal<>(this));
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new DeathWormAIAttackGoal(this));
        this.goalSelector.addGoal(3, new DeathWormAIJumpGoal(this, 12));
        this.goalSelector.addGoal(4, new DeathWormAIFindSandTargetGoal(this, 10));
        this.goalSelector.addGoal(5, new DeathWormAIGetInSandGoal(this, 1.0D));
        this.goalSelector.addGoal(6, new DeathWormAIWanderGoal(this, 1));
        this.targetSelector.addGoal(2, new OwnerHurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new OwnerHurtTargetGoal(this));
        this.targetSelector.addGoal(4, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(4, this.targetItemsGoal = new DeathwormAITargetItemsGoal<>(this, false, false));
        this.targetSelector.addGoal(5, new DeathWormAITargetGoal<>(this, LivingEntity.class, false, (input, level) -> {
            if (DeathWormEntity.this.isTame()) {
                return input instanceof Monster;
            } else if (input != null) {
                if (input.isInWater() || !DragonUtils.isAlive(input) || DeathWormEntity.this.isOwnedBy(input)) {
                    return false;
                }

                if (input instanceof Player || input instanceof Animal) {
                    return true;
                }

                return IafCommonConfig.INSTANCE.deathworm.attackMonsters.getValue();
            }

            return false;
        }));
    }

    @Override
    public void setConfigurableAttributes() {
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(Math.min(0.2D, 0.15D * this.getAgeScale()));
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Math.max(1, IafCommonConfig.INSTANCE.deathworm.attackDamage.getValue() * this.getAgeScale()));
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(6, IafCommonConfig.INSTANCE.deathworm.maxHealth.getValue() * this.getAgeScale()));
        this.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(IafCommonConfig.INSTANCE.deathworm.targetSearchLength.getValue());
    }

    @Override
    public LookControl getLookControl() {
        return this.lookHelper;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    public boolean getCanSpawnHere() {
        int i = Mth.floor(this.getX());
        int j = Mth.floor(this.getBoundingBox().minY);
        int k = Mth.floor(this.getZ());
        BlockPos blockpos = new BlockPos(i, j, k);
        this.level().getBlockState(blockpos.below()).is(BlockTags.SAND);
        return this.level().getBlockState(blockpos.below()).is(BlockTags.SAND)
                && this.level().getMaxLocalRawBrightness(blockpos) > 8;
    }

    public void onUpdateParts() {
        if (this.isRemoved()) return;
        for (int i = 0; i < this.segments.length; i++) {
            if (this.segments[i] != null && !this.segments[i].isRemoved()) continue;
            this.segments[i] = new SlowPartEntity(this, (-0.8F - (i * 0.8F)), 0, 0, 0.7F, 0.7F, 1);
            this.segments[i].copyPosition(this);
            this.segments[i].updateScale(this.getAgeScale());
        }
        for (SlowPartEntity<DeathWormEntity> entity : this.segments)
            entity.updatePosition();
        this.updatePartIds();
    }

    public void updateScale(float scale) {
        for (SlowPartEntity<DeathWormEntity> entity : this.segments)
            if (entity != null && !entity.isRemoved())
                entity.updateScale(scale);
    }

    private void updatePartIds() {
        for (int i = 0; i < this.segments.length; i++)
            if (this.segments[i] != null)
                this.segments[i].setId(this.getId() + i + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        this.updatePartIds();
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.segments;
    }

    @Override
    public int getBaseExperienceReward(ServerLevel level) {
        return this.getAgeScale() > 3 ? 20 : 10;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    private void clearSegments() {
        for (Entity entity : this.segments)
            if (entity != null && !entity.isRemoved())
                entity.remove(RemovalReason.DISCARDED);
    }

    public void setExplosive(boolean explosive, Player thrower) {
        this.willExplode = true;
        this.ticksTillExplosion = 60;
        this.thrower = thrower;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity entityIn) {
        if (this.getAnimation() != ANIMATION_BITE) {
            this.setAnimation(ANIMATION_BITE);
            this.playSound(this.getAgeScale() > 3 ? IafSounds.DEATHWORM_GIANT_ATTACK.get() : IafSounds.DEATHWORM_ATTACK.get(), 1, 1);
        }
        if (this.getRandom().nextInt(3) == 0 && this.getAgeScale() > 1 && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            if (!NeoForge.EVENT_BUS.post(new GriefBreakBlockEvent(this, entityIn.getX(), entityIn.getY(), entityIn.getZ())).isCanceled()) {
                BlockLaunchExplosion.explode(this.level(), this, entityIn.getX(), entityIn.getY(), entityIn.getZ(), this.getAgeScale());
            }
        }
        return false;
    }

    @Override
    public void die(DamageSource cause) {
        this.clearSegments();
        super.die(cause);
    }

    @Override
    protected void checkFallDamage(double y, boolean onGroundIn, BlockState state, BlockPos pos) {
    }

    @Override
    protected void dropFromLootTable(ServerLevel level, DamageSource source, boolean hitByPlayer) {
        // Mob.getLootTable is final in 26.1.2, so the old selector is not a loot hook.
        // Keep explicitly assigned custom tables and use the variant only for the default.
        if (this.getLootTable().equals(this.getType().getDefaultLootTable())) {
            ResourceKey<LootTable> selected = this.getDefaultLootTable();
            if (selected != null) {
                this.dropFromLootTable(level, source, hitByPlayer, selected);
                return;
            }
        }
        super.dropFromLootTable(level, source, hitByPlayer);
    }

    protected ResourceKey<LootTable> getDefaultLootTable() {
        return switch (this.getVariant()) {
            case 0 -> ResourceKey.create(Registries.LOOT_TABLE, this.getAgeScale() > 3 ? TAN_GIANT_LOOT : TAN_LOOT);
            case 1 -> ResourceKey.create(Registries.LOOT_TABLE, this.getAgeScale() > 3 ? RED_GIANT_LOOT : RED_LOOT);
            case 2 -> ResourceKey.create(Registries.LOOT_TABLE, this.getAgeScale() > 3 ? WHITE_GIANT_LOOT : WHITE_LOOT);
            default -> null;
        };
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel serverWorld, AgeableMob ageable) {
        return null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
        builder.define(SCALE, 1F);
        builder.define(CONTROL_STATE, (byte) 0);
        builder.define(WORM_AGE, 10);
        builder.define(HOME, BlockPos.ZERO);
        builder.define(JUMP_TICKS, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", this.getVariant());
        output.putInt("GrowthCounter", this.growthCounter);
        output.putFloat("Scale", this.getDeathwormScale());
        output.putInt("WormAge", this.getWormAge());
        output.putLong("WormHome", this.getWormHome().asLong());
        output.putBoolean("WillExplode", this.willExplode);
        this.clearSegments();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setVariant(input.getIntOr("Variant", 0));
        this.growthCounter = input.getIntOr("GrowthCounter", 0);
        this.setDeathWormScale(input.getFloatOr("Scale", 1));
        this.setWormAge(input.getIntOr("WormAge", 10));
        this.setWormHome(BlockPos.of(input.getLongOr("WormHome", BlockPos.ZERO.asLong())));
        this.willExplode = input.getBooleanOr("WillExplode", false);
        this.setConfigurableAttributes();
    }

    private void setStateField(int i, boolean newState) {
        byte prevState = this.entityData.get(CONTROL_STATE);
        if (newState) {
            this.entityData.set(CONTROL_STATE, (byte) (prevState | (1 << i)));
        } else {
            this.entityData.set(CONTROL_STATE, (byte) (prevState & ~(1 << i)));
        }
    }

    @Override
    public byte getControlState() {
        return this.entityData.get(CONTROL_STATE);
    }

    @Override
    public void setControlState(byte state) {
        this.entityData.set(CONTROL_STATE, state);
    }

    public int getVariant() {
        return this.entityData.get(VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, variant);
    }

    public int getWormJumping() {
        return this.entityData.get(JUMP_TICKS);
    }

    public void setWormJumping(int jump) {
        this.entityData.set(JUMP_TICKS, jump);
    }

    public BlockPos getWormHome() {
        return this.entityData.get(HOME);
    }

    public void setWormHome(BlockPos home) {
        if (home instanceof BlockPos) {
            this.entityData.set(HOME, home);
        }
    }

    public int getWormAge() {
        return Math.max(1, this.entityData.get(WORM_AGE));
    }

    public void setWormAge(int age) {
        this.entityData.set(WORM_AGE, age);
    }

    @Override
    public float getAgeScale() {
        return Math.min(this.getDeathwormScale() * (this.getWormAge() / 5F), 7F);
    }

    public float getDeathwormScale() {
        float scale = this.entityData.get(SCALE);
        if (scale == 0) {
            scale = (float) RandomHelper.nextDouble(1, 7);
            this.setDeathWormScale(scale);
        }
        return scale;
    }

    public void setDeathWormScale(float scale) {
        this.entityData.set(SCALE, scale);
        this.refreshDirtyAttributes();
        this.updateScale(scale * (this.getWormAge() / 5F));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor worldIn, DifficultyInstance difficultyIn, EntitySpawnReason reason, SpawnGroupData spawnDataIn) {
        spawnDataIn = super.finalizeSpawn(worldIn, difficultyIn, reason, spawnDataIn);
        this.setVariant(this.getRandom().nextInt(3));
        float size = 0.25F + (float) (Math.random() * 0.35F);
        this.setDeathWormScale(this.getRandom().nextInt(20) == 0 ? size * 4 : size);
        return spawnDataIn;
    }

    @Override
    public void positionRider(Entity passenger, MoveFunction callback) {
        super.positionRider(passenger, callback);
        if (this.hasPassenger(passenger)) {
            this.setYBodyRot(passenger.getYRot());
            float radius = -0.5F * this.getAgeScale();
            float angle = (0.01745329251F * this.yBodyRot);
            double extraX = radius * Mth.sin((float) (Math.PI + angle));
            double extraZ = radius * Mth.cos(angle);
            passenger.setPos(this.getX() + extraX, this.getY() + this.getEyeHeight() - 0.55F, this.getZ() + extraZ);
        }
    }

    @Override
    public LivingEntity getControllingPassenger() {
        for (Entity passenger : this.getPassengers())
            if (passenger instanceof Player player)
                return player;
        return null;
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        if (this.isLocalInstanceAuthoritative() && this.up() && this.onGround())
            this.jumpFromGround();
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        if (!this.isLocalInstanceAuthoritative()) return Vec3.ZERO;
        if (this.isSandNavigator) this.switchNavigator(false);
        double x = this.getX();
        double z = this.getZ();
        double speed = 1.8F * this.getRideSpeedModifier();
        if (player.xxa != 0 || player.zza != 0) {
            Vec3 direction = player.getLookAngle();
            if (player.zza < 0)
                direction = direction.yRot((float) Math.PI);
            else if (player.xxa > 0)
                direction = direction.yRot((float) Math.PI * 0.5F);
            else if (player.xxa < 0)
                direction = direction.yRot((float) Math.PI * -0.5F);
            if (player.xxa != 0) speed *= 0.25D;
            if (player.zza < 0) speed *= 0.15D;
            x += direction.x * 10;
            z += direction.z * 10;
        }
        // Preserve the original target-based steering, including turn limits and key priority.
        // The rider's client must tick the controls because server AI cannot drive this vehicle.
        this.moveControl.setWantedPosition(x, this.processRiderY(this.getY()), z, speed);
        this.moveControl.tick();
        this.jumpControl.tick();
        return new Vec3(0, 0, this.zza);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.getWormAge() > 4 && player.getVehicle() == null && player.getMainHandItem().is(Items.FISHING_ROD) && player.getOffhandItem().is(Items.FISHING_ROD)) {
            player.startRiding(this);
            return this.level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    private void switchNavigator(boolean inSand) {
        if (inSand) {
            this.moveControl = new SandMoveHelper();
            this.navigation = new DeathWormSandNavigation(this, this.level());
            this.isSandNavigator = true;
        } else {
            this.moveControl = new MoveControl(this);
            this.navigation = new DeathWormLandNavigation(this, this.level());
            this.isSandNavigator = false;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALLING_BLOCK)) return false;
        if (this.isVehicle() && source.getEntity() != null && this.getControllingPassenger() != null && source.getEntity() == this.getControllingPassenger())
            return false;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void move(MoverType typeIn, Vec3 pos) {
        super.move(typeIn, pos);
    }

    @Override
    public boolean isInWall() {
        return !this.isInSand() && super.isInWall();
    }

    @Override
    protected void moveTowardsClosestSpace(double x, double y, double z) {
        Vec3 blockpos = new Vec3(x, y, z);
        Vec3i vec3i = new Vec3i((int) Math.round(blockpos.x()), (int) Math.round(blockpos.y()), (int) Math.round(blockpos.z()));
        Vec3 vector3d = new Vec3(x - blockpos.x(), y - blockpos.y(), z - blockpos.z());
        BlockPos.MutableBlockPos blockpos$mutable = new BlockPos.MutableBlockPos();
        Direction direction = Direction.UP;
        double d0 = Double.MAX_VALUE;

        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP}) {
            blockpos$mutable.setWithOffset(vec3i, dir);
            if (!this.level().getBlockState(blockpos$mutable).isCollisionShapeFullBlock(this.level(), blockpos$mutable)
                    || this.level().getBlockState(blockpos$mutable).is(BlockTags.SAND)) {
                double d1 = vector3d.get(dir.getAxis());
                double d2 = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0D - d1 : d1;
                if (d2 < d0) {
                    d0 = d2;
                    direction = dir;
                }
            }
        }

        float f = this.random.nextFloat() * 0.2F + 0.1F;
        float f1 = (float) direction.getAxisDirection().getStep();
        Vec3 vector3d1 = this.getDeltaMovement().scale(0.75D);
        if (direction.getAxis() == Direction.Axis.X) {
            this.setDeltaMovement(f1 * f, vector3d1.y, vector3d1.z);
        } else if (direction.getAxis() == Direction.Axis.Y) {
            this.setDeltaMovement(vector3d1.x, f1 * f, vector3d1.z);
        } else if (direction.getAxis() == Direction.Axis.Z) {
            this.setDeltaMovement(vector3d1.x, vector3d1.y, f1 * f);
        }
    }

    private void refreshDirtyAttributes() {
        this.setConfigurableAttributes();
        this.setHealth((float) this.getAttribute(Attributes.MAX_HEALTH).getBaseValue());
    }

    @Override
    public boolean killedEntity(ServerLevel world, LivingEntity entity, DamageSource source) {
        if (this.isTame()) {
            this.heal(14);
            return false;
        }
        return true;
    }

    @Override
    protected boolean considersEntityAsAlly(Entity entityIn) {
        if (this.isTame()) {
            LivingEntity livingentity = this.getOwner();
            if (entityIn == livingentity) return true;
            if (entityIn instanceof TamableAnimal tameable) return tameable.isOwnedBy(livingentity);
            if (livingentity != null) return livingentity.isAlliedTo(entityIn);
        }
        return super.considersEntityAsAlly(entityIn);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        this.prevJumpProgress = this.jumpProgress;
        if (this.getWormJumping() > 0 && this.jumpProgress < 5F) this.jumpProgress++;
        if (this.getWormJumping() == 0 && this.jumpProgress > 0F) this.jumpProgress--;
        if (this.isInSand() && this.horizontalCollision) this.setDeltaMovement(this.getDeltaMovement().add(0, 0.05, 0));
        if (this.getWormJumping() > 0) {
            float f2 = (float) -((float) this.getDeltaMovement().y * (double) (180F / (float) Math.PI));
            this.setXRot(f2);
            if (this.isInSand() || this.onGround()) this.setWormJumping(this.getWormJumping() - 1);
        }
        if (this.level().getDifficulty() == Difficulty.PEACEFUL && this.getTarget() instanceof Player)
            this.setTarget(null);
        if (this.getTarget() != null && (!this.getTarget().isAlive() || !DragonUtils.isAlive(this.getTarget())))
            this.setTarget(null);
        if (this.willExplode) {
            if (this.ticksTillExplosion == 0) {
                if (!NeoForge.EVENT_BUS.post(new GriefBreakBlockEvent(this, this.getX(), this.getY(), this.getZ())).isCanceled())
                    this.level().explode(this.thrower, this.getX(), this.getY(), this.getZ(), 2.5F * this.getAgeScale(), false, Level.ExplosionInteraction.MOB);
                this.thrower = null;
            } else this.ticksTillExplosion--;
        }
        if (this.isInSandStrict()) this.setDeltaMovement(this.getDeltaMovement().add(0, 0.08D, 0));
        if (this.growthCounter > 1000 && this.getWormAge() < 5) {
            this.growthCounter = 0;
            this.setWormAge(Math.min(5, this.getWormAge() + 1));
            this.clearSegments();
            this.heal(15);
            this.setDeathWormScale(this.getDeathwormScale());
            if (this.level().isClientSide())
                for (int i = 0; i < 10 * this.getAgeScale(); i++)
                    this.level().addParticle(ParticleTypes.HAPPY_VILLAGER, this.getX() + (double) (this.random.nextFloat() * this.getBbWidth() * 2.0F) - (double) this.getBbWidth(), this.getSurface((int) Math.floor(this.getX()), (int) Math.floor(this.getY()), (int) Math.floor(this.getZ())) + 0.5F, this.getZ() + (double) (this.random.nextFloat() * this.getBbWidth() * 2.0F) - (double) this.getBbWidth(), this.random.nextGaussian() * 0.02D, this.random.nextGaussian() * 0.02D, this.random.nextGaussian() * 0.02D);
        }
        if (this.getWormAge() < 5) this.growthCounter++;
        if (this.getControllingPassenger() != null && this.getTarget() != null) {
            this.getNavigation().stop();
            this.setTarget(null);
        }
        //this.faceEntity(this.getAttackTarget(), 10.0F, 10.0F);
           /* if (dist >= 4.0D * getRenderScale() && dist <= 16.0D * getRenderScale() && (this.isInSand() || this.onGround)) {
                this.setWormJumping(true);
                double d0 = this.getAttackTarget().getPosX() - this.getPosX();
                double d1 = this.getAttackTarget().getPosZ() - this.getPosZ();
                float leap = MathHelper.sqrt(d0 * d0 + d1 * d1);
                if ((double) leap >= 1.0E-4D) {
                    this.setMotion(this.getMotion().add(d0 / (double) leap * 0.5D, 0.15F, d1 / (double) leap * 0.5D));
                }
                this.setAnimation(ANIMATION_BITE);
            }*/
        if (this.getTarget() != null && this.distanceTo(this.getTarget()) < Math.min(4, 4D * this.getAgeScale()) && this.getAnimation() == ANIMATION_BITE && this.getAnimationTick() == 5) {
            float f = (float) this.getAttribute(Attributes.ATTACK_DAMAGE).getValue();
            this.getTarget().hurt(this.level().damageSources().mobAttack(this), f);
            this.setDeltaMovement(this.getDeltaMovement().add(0, -0.4F, 0));
        }

    }

    public int getWormBrightness(boolean sky) {
        Vec3 vec3 = this.getEyePosition(1.0F);
        BlockPos eyePos = BlockPos.containing(vec3);
        while (eyePos.getY() < 256 && !this.level().isEmptyBlock(eyePos)) {
            eyePos = eyePos.above();
        }
        return this.level().getBrightness(sky ? LightLayer.SKY : LightLayer.BLOCK, eyePos.above());
    }

    public int getSurface(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        while (!this.level().isEmptyBlock(pos)) {
            pos = pos.above();
        }
        return pos.getY();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return this.getAgeScale() > 3 ? IafSounds.DEATHWORM_GIANT_IDLE.get() : IafSounds.DEATHWORM_IDLE.get();
    }


    @Override
    protected SoundEvent getHurtSound(DamageSource damageSourceIn) {
        return this.getAgeScale() > 3 ? IafSounds.DEATHWORM_GIANT_HURT.get() : IafSounds.DEATHWORM_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return this.getAgeScale() > 3 ? IafSounds.DEATHWORM_GIANT_DIE.get() : IafSounds.DEATHWORM_DIE.get();
    }

    @Override
    public void tick() {
        super.tick();
        this.refreshDimensions();
        this.onUpdateParts();
        if (this.tickCount == 1)
            this.updateScale(this.getAgeScale());
        if (this.attack() && this.getControllingPassenger() != null && this.getControllingPassenger() instanceof Player) {
            LivingEntity target = DragonUtils.riderLookingAtEntity(this, this.getControllingPassenger(), 3);
            if (this.getAnimation() != ANIMATION_BITE) {
                this.setAnimation(ANIMATION_BITE);
                this.playSound(this.getAgeScale() > 3 ? IafSounds.DEATHWORM_GIANT_ATTACK.get() : IafSounds.DEATHWORM_ATTACK.get(), 1, 1);
                if (this.getRandom().nextInt(3) == 0 && this.getAgeScale() > 1) {
                    float radius = 1.5F * this.getAgeScale();
                    float angle = (0.01745329251F * this.yBodyRot);
                    double extraX = radius * Mth.sin((float) (Math.PI + angle));
                    double extraZ = radius * Mth.cos(angle);
                    BlockLaunchExplosion.explode(this.level(), this, this.getX() + extraX, this.getY() - this.getEyeHeight(), this.getZ() + extraZ, this.getAgeScale() * 0.75F);
                }
            }
            if (target != null) {
                target.hurt(this.level().damageSources().mobAttack(this), ((int) this.getAttribute(Attributes.ATTACK_DAMAGE).getValue()));
            }
        }
        if (this.isInSand()) {
            BlockPos pos = new BlockPos(this.getBlockX(), this.getSurface(this.getBlockX(), this.getBlockY(), this.getBlockZ()), this.getBlockZ()).below();
            BlockState state = this.level().getBlockState(pos);
            if (state.isSolidRender() && this.level().isClientSide())
                this.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), this.getX() + (double) (this.random.nextFloat() * this.getBbWidth() * 2.0F) - (double) this.getBbWidth(), this.getSurface((int) Math.floor(this.getX()), (int) Math.floor(this.getY()), (int) Math.floor(this.getZ())) + 0.5F, this.getZ() + (double) (this.random.nextFloat() * this.getBbWidth() * 2.0F) - (double) this.getBbWidth(), this.random.nextGaussian() * 0.02D, this.random.nextGaussian() * 0.02D, this.random.nextGaussian() * 0.02D);
            if (this.tickCount % 10 == 0) this.playSound(SoundEvents.SAND_BREAK, 1, 0.5F);
        }
        boolean inSand = this.isInSand() || this.getControllingPassenger() == null;
        if (inSand && !this.isSandNavigator) this.switchNavigator(true);
        if (!inSand && this.isSandNavigator) this.switchNavigator(false);
        if (this.level().isClientSide()) this.tail_buffer.calculateChainSwingBuffer(90, 20, 5F, this);

        AnimationHandler.INSTANCE.updateAnimations(this);
    }

    public boolean up() {
        return (this.entityData.get(CONTROL_STATE) & 1) == 1;
    }

    public boolean dismountIAF() {
        return (this.entityData.get(CONTROL_STATE) >> 1 & 1) == 1;
    }

    public boolean attack() {
        return (this.entityData.get(CONTROL_STATE) >> 2 & 1) == 1;
    }

    @Override
    public void up(boolean up) {
        this.setStateField(0, up);
    }

    @Override
    public void down(boolean down) {

    }

    @Override
    public void dismount(boolean dismount) {
        this.setStateField(1, dismount);
    }

    @Override
    public void attack(boolean attack) {
        this.setStateField(2, attack);
    }

    @Override
    public void strike(boolean strike) {
    }

    public boolean isSandBelow() {
        int i = Mth.floor(this.getX());
        int j = Mth.floor(this.getY() + 1);
        int k = Mth.floor(this.getZ());
        BlockPos blockpos = new BlockPos(i, j, k);
        BlockState BlockState = this.level().getBlockState(blockpos);
        return BlockState.is(BlockTags.SAND);
    }

    public boolean isInSand() {
        return this.getControllingPassenger() == null && this.isInSandStrict();
    }

    public boolean isInSandStrict() {
        return this.level().getBlockState(this.blockPosition()).is(BlockTags.SAND);
    }

    @Override
    public int getAnimationTick() {
        return this.animationTick;
    }

    @Override
    public void setAnimationTick(int tick) {
        this.animationTick = tick;
    }

    @Override
    public Animation getAnimation() {
        return this.currentAnimation;
    }

    @Override
    public void setAnimation(Animation animation) {
        this.currentAnimation = animation;
    }

    @Override
    public Animation[] getAnimations() {
        return new Animation[]{ANIMATION_BITE};
    }

    public Entity[] getWormParts() {
        return this.segments;
    }

    @Override
    public int getMaxHeadYRot() {
        return 10;
    }

    @Override
    public boolean shouldAnimalsFear(Entity entity) {
        return true;
    }

    @Override
    public boolean canBeTurnedToStone() {
        return false;
    }

    @Override
    public boolean canPassThrough(BlockPos pos, BlockState state, VoxelShape shape) {
        return this.level().getBlockState(pos).is(BlockTags.SAND);
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    public boolean isRidingPlayer(Player player) {
        return this.getRidingPlayer() != null && player != null && this.getRidingPlayer().getUUID().equals(player.getUUID());
    }

    @Override
    public Player getRidingPlayer() {
        if (this.getControllingPassenger() instanceof Player player)
            return player;
        return null;
    }

    @Override
    public double getRideSpeedModifier() {
        return this.isInSand() ? 1.5F : 1F;
    }

    public double processRiderY(double y) {
        return this.isInSand() ? y + 0.2F : y;
    }

    public class SandMoveHelper extends MoveControl {
        private final DeathWormEntity worm = DeathWormEntity.this;

        public SandMoveHelper() {
            super(DeathWormEntity.this);
        }

        @Override
        public void tick() {
            if (this.operation == Operation.MOVE_TO) {
                double d1 = this.wantedY - this.worm.getY();
                double d2 = this.wantedZ - this.worm.getZ();
                Vec3 Vector3d = new Vec3(this.wantedX - this.worm.getX(), this.wantedY - this.worm.getY(), this.wantedZ - this.worm.getZ());
                double d0 = Vector3d.length();
                if (d0 < (double) 2.5000003E-7F) {
                    this.mob.setZza(0.0F);
                } else {
                    this.speedModifier = 1.0F;
                    this.worm.setDeltaMovement(this.worm.getDeltaMovement().add(Vector3d.scale(this.speedModifier * 0.05D / d0)));
                    Vec3 Vector3d1 = this.worm.getDeltaMovement();
                    this.worm.setYRot(-((float) Mth.atan2(Vector3d1.x, Vector3d1.z)) * (180F / (float) Math.PI));
                }
            }
        }
    }
}
