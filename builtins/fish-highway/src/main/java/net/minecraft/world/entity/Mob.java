package net.minecraft.world.entity;

import net.minecraft.EntityCreature;
import net.minecraft.SharedMonsterAttributes;
import net.minecraft.World;
import net.minecraft.WorldServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.control.*;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.sensing.Sensing;
import net.minecraft.world.phys.Vec3;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.BrainAccess;

/** Opt-in host for mod entities. Owns the AI tick instead of running two sets of controls. */
public abstract class Mob extends EntityCreature implements PathNavigation.Owner {
    protected final GoalSelector goalSelector = new GoalSelector();
    protected final GoalSelector targetSelector = new GoalSelector();
    protected MoveControl<?> moveControl = new MoveControl<>(this);
    protected LookControl lookControl = new StandardLookControl(this);
    protected JumpControl jumpControl = new JumpControl(this);
    protected PathNavigation navigation;
    private final Sensing sensing = new Sensing(this);
    private final BodyRotationControl bodyRotationControl;
    private World navigationWorld;
    private boolean noGravity;
    public float yya;

    protected Mob(World world) {
        super(world);
        navigationWorld = world;
        navigation = createNavigation(world);
        bodyRotationControl = createBodyControl();
        if (!world.isRemote) registerGoals();
    }

    protected void registerGoals() {}
    protected PathNavigation createNavigation(World level) { return new GroundPathNavigation(this, level); }
    protected BodyRotationControl createBodyControl() { return new BodyRotationControl(this); }
    public MoveControl<?> getMoveControl() { return moveControl; }
    public LookControl getLookControl() { return lookControl; }
    public JumpControl getJumpControl() { return jumpControl; }
    @Override public PathNavigation getNavigation() {
        if (navigationWorld != worldObj) {
            navigation.stop();
            navigationWorld = worldObj;
            navigation = createNavigation(worldObj);
        }
        return navigation;
    }

    public Sensing getSensing() { return sensing; }
    public boolean wantsToPickUp(WorldServer level, net.minecraft.ItemStack stack) {
        return stack != null && canPickUpLoot() && !canNeverPickUpItem(stack.getItem());
    }

    public BlockPos blockPosition() { return BlockPos.containing(posX, posY, posZ); }
    public Vec3 position() { return new Vec3(posX, posY, posZ); }
    public int getMaxHeadXRot() { return 40; }
    public int getMaxHeadYRot() { return 75; }
    public int getHeadRotSpeed() { return 10; }
    public boolean isLookControlActive() { return true; }
    public int getNoActionTime() { return despawn_counter; }
    public double getFlyingSpeed() { return getEntityAttributeValue(SharedMonsterAttributes.movementSpeed); }
    public void setNoGravity(boolean value) { noGravity = value; }
    public void setYya(float value) { yya = value; }

    @Override protected boolean isAIEnabled() { return true; }

    @Override protected void updateAITasks() {
        if (isDecoy() || !(worldObj instanceof WorldServer level)) return;
        tryDespawnEntity();
        if (isDead) return;
        sensing.tick();
        if ((ticksExisted + entityId) % 2 != 0 && ticksExisted > 1) {
            targetSelector.tickRunningGoals(false);
            goalSelector.tickRunningGoals(false);
        } else {
            targetSelector.tick();
            goalSelector.tick();
        }
        updateAITick();
        if (this instanceof Brain.Owner<?>) ((BrainAccess)this).highway$brainRuntime().tick(level, this);
        getNavigation().tick();
        moveControl.tick();
        if (isLookControlActive()) lookControl.tick();
        jumpControl.tick();
    }

    @Override protected float func_110146_f(float yaw, float distance) {
        bodyRotationControl.clientTick();
        return distance;
    }

    @Override public void moveEntityWithHeading(float strafe, float forward) {
        if (noGravity) {
            moveFlying(strafe, forward, 0.1F);
            motionY += yya * 0.1;
            moveEntity(motionX, motionY, motionZ);
            motionX *= 0.91;
            motionY *= 0.91;
            motionZ *= 0.91;
        } else {
            if (isInWater()) motionY += yya * 0.02;
            super.moveEntityWithHeading(strafe, forward);
        }
    }
}
