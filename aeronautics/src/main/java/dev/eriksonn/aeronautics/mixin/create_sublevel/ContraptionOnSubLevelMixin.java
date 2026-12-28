package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.Contraption;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.api.physics.mass.MassTracker;
import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.physics.floating_block.FloatingClusterContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * Makes Create contraptions ride Sable sub-levels (ships): the contraption becomes a kinematic body of the ship it is
 * anchored inside, so it draws, carries mass and collides together with the hull.
 * <p>
 * Sable's contract: positions and orientation are reported in the parent sub-level's own space (the plot coordinates a
 * contraption assembled on a ship already uses), while bounds, block access and mass use the contraption's local block
 * grid (the same grid {@code Contraption#getBlocks()} is keyed by).
 */
@Mixin(AbstractContraptionEntity.class)
public abstract class ContraptionOnSubLevelMixin implements KinematicContraption {
    @Shadow
    public abstract Contraption getContraption();

    @Shadow
    public abstract Vec3 applyRotation(Vec3 localPos, float partialTicks);

    @Unique
    private final FloatingClusterContainer aeronautics$floatingClusters = new FloatingClusterContainer();

    @Unique
    @Nullable
    private MassTracker aeronautics$massTracker;

    @Unique
    @Nullable
    private Contraption aeronautics$trackedContraption;

    @Unique
    @Nullable
    private BoundingBox3i aeronautics$localBounds;

    @Unique
    @Nullable
    private ServerSubLevel aeronautics$registeredIn;

    @Unique
    private boolean aeronautics$registeredInPipeline;

    @Unique
    @Nullable
    private SubLevel aeronautics$lastLoggedParent;

    @Override
    public void sable$getLocalBounds(final BoundingBox3i bounds) {
        final BoundingBox3i local = this.aeronautics$bounds();
        bounds.setUnchecked(local.minX(), local.minY(), local.minZ(), local.maxX(), local.maxY(), local.maxZ());
    }

    @Override
    public BlockGetter sable$blockGetter() {
        final Contraption contraption = this.getContraption();
        return contraption == null ? EmptyBlockGetter.INSTANCE : contraption.getContraptionWorld();
    }

    @Override
    public MassTracker sable$getMassTracker() {
        final Contraption contraption = this.getContraption();
        if (this.aeronautics$massTracker == null || this.aeronautics$trackedContraption != contraption) {
            this.aeronautics$trackedContraption = contraption;
            this.aeronautics$localBounds = null;
            this.aeronautics$massTracker = MassTracker.build(this.sable$blockGetter(), this.aeronautics$bounds());
        }
        return this.aeronautics$massTracker;
    }

    @Override
    public Vector3dc sable$getPosition(final double partialTick) {
        final Entity self = (Entity) (Object) this;
        final double x = Mth.lerp(partialTick, self.xo, self.getX());
        final double y = Mth.lerp(partialTick, self.yo, self.getY());
        final double z = Mth.lerp(partialTick, self.zo, self.getZ());
        final Vector3dc centerOfMass = this.sable$getMassTracker().getCenterOfMass();
        if (centerOfMass == null) {
            return new Vector3d(x, y, z);
        }
        // Sable reports the centre of mass, rotated about the contraption's anchor.
        final Vec3 local = new Vec3(centerOfMass.x(), centerOfMass.y(), centerOfMass.z());
        final Vec3 rotated = this.applyRotation(local, (float) partialTick);
        final Vector3d absolute = new Vector3d(x + rotated.x, y + rotated.y, z + rotated.z);
        return this.aeronautics$localToMount() ? this.aeronautics$toMountFrame(absolute, partialTick) : absolute;
    }

    /**
     * Whether Sable wants the body pose in the parent sub-level's own frame. The engine binds the body to the mount it
     * finds from that position, and a rotation-dependent offset in-world pointed at the pose being local to the mount.
     */
    @Unique
    private boolean aeronautics$localToMount() {
        return Boolean.getBoolean("aeronautics.contraptionLocalPose");
    }

    @Unique
    private Vector3dc aeronautics$toMountFrame(final Vector3dc absolute, final double partialTick) {
        final Entity self = (Entity) (Object) this;
        final SubLevel parent = Sable.HELPER.getContaining(self.level(), self.position());
        if (parent == null) {
            return absolute;
        }
        return JOMLConversion.toJOML(parent.logicalPose()
                .transformPositionInverse(JOMLConversion.toMojang(absolute)));
    }

    @Unique
    private Quaterniond aeronautics$orientationInMountFrame(final Quaterniond own, final double partialTick) {
        final Entity self = (Entity) (Object) this;
        final SubLevel parent = Sable.HELPER.getContaining(self.level(), self.position());
        if (parent == null) {
            return own;
        }
        return new Quaterniond(parent.logicalPose().orientation()).conjugate().mul(own);
    }

    @Override
    public Quaterniond sable$getOrientation(final double partialTick) {
        // The contraption's own rotation matrix is authoritative; applyRotation() also folds in the anchor offset, which
        // turned a stationary contraption into a rotated body.
        final com.zurrtum.create.foundation.collision.Matrix3d state = ((AbstractContraptionEntity) (Object) this)
                .getRotationState().asMatrix();
        final Vec3 xAxis = state.transform(new Vec3(1, 0, 0));
        final Vec3 yAxis = state.transform(new Vec3(0, 1, 0));
        final Vec3 zAxis = state.transform(new Vec3(0, 0, 1));
        final Matrix3d basis = new Matrix3d();
        basis.setColumn(0, xAxis.x, xAxis.y, xAxis.z);
        basis.setColumn(1, yAxis.x, yAxis.y, yAxis.z);
        basis.setColumn(2, zAxis.x, zAxis.y, zAxis.z);
        final Quaterniond own = new Quaterniond().setFromNormalized(basis);
        return this.aeronautics$localToMount() ? this.aeronautics$orientationInMountFrame(own, partialTick) : own;
    }

    @Override
    public Map<BlockPos, BlockSubLevelLiftProvider.LiftProviderContext> sable$liftProviders() {
        return Map.of();
    }

    @Override
    public FloatingClusterContainer sable$getFloatingClusterContainer() {
        return this.aeronautics$floatingClusters;
    }

    @Override
    public boolean sable$shouldCollide() {
        return true;
    }

    @Override
    public boolean sable$isValid() {
        return !((Entity) (Object) this).isRemoved();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void aeronautics$syncSubLevelRegistration(final CallbackInfo ci) {
        this.aeronautics$syncRegistration();
    }

    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"))
    private void aeronautics$unregisterOnRemove(final RemovalReason reason, final CallbackInfo ci) {
        this.aeronautics$unregister();
    }

    @Unique
    private BoundingBox3i aeronautics$bounds() {
        final Contraption contraption = this.getContraption();
        if (this.aeronautics$localBounds != null && this.aeronautics$trackedContraption == contraption) {
            return this.aeronautics$localBounds;
        }
        int minX = 0, minY = 0, minZ = 0, maxX = 0, maxY = 0, maxZ = 0;
        boolean any = false;
        if (contraption != null) {
            for (final BlockPos pos : contraption.getBlocks().keySet()) {
                if (!any) {
                    minX = maxX = pos.getX();
                    minY = maxY = pos.getY();
                    minZ = maxZ = pos.getZ();
                    any = true;
                    continue;
                }
                minX = Math.min(minX, pos.getX());
                minY = Math.min(minY, pos.getY());
                minZ = Math.min(minZ, pos.getZ());
                maxX = Math.max(maxX, pos.getX());
                maxY = Math.max(maxY, pos.getY());
                maxZ = Math.max(maxZ, pos.getZ());
            }
        }
        this.aeronautics$localBounds = new BoundingBox3i(minX, minY, minZ, maxX, maxY, maxZ);
        return this.aeronautics$localBounds;
    }

    @Unique
    private void aeronautics$syncRegistration() {
        final Entity self = (Entity) (Object) this;
        if (!(self.level() instanceof final ServerLevel level)) {
            return;
        }
        final Contraption contraption = this.getContraption();
        if (contraption == null || contraption.getBlocks().isEmpty()) {
            this.aeronautics$unregister();
            return;
        }
        final SubLevel parent = Sable.HELPER.getContaining(level, self.position());
        if (parent == this.aeronautics$registeredIn) {
            return;
        }
        if (parent != this.aeronautics$lastLoggedParent) {
            this.aeronautics$lastLoggedParent = parent;
            dev.eriksonn.aeronautics.Aeronautics.LOGGER.info("CONTRAPTIONDBG parent pos={} parent={}",
                    self.position(), parent);
        }
        this.aeronautics$unregister();
        if (!(parent instanceof final ServerSubLevel serverSubLevel)) {
            return;
        }
        final SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.get(level);
        if (physics == null) {
            return;
        }
        // Sable snapshots the voxel geometry on add and dereferences the centre of mass, so an empty contraption must
        // not be handed over.
        final MassTracker tracker = this.sable$getMassTracker();
        if (tracker.getCenterOfMass() == null || tracker.getMass() <= 0.0) {
            return;
        }
        dev.eriksonn.aeronautics.Aeronautics.LOGGER.info("CONTRAPTIONDBG register pos={} mass={} sub={}", self.position(), tracker.getMass(), serverSubLevel);
        final BoundingBox3i dbgBounds = this.aeronautics$bounds();
        final org.joml.Vector3dc dbgCom = tracker.getCenterOfMass();
        dev.eriksonn.aeronautics.Aeronautics.LOGGER.info("CONTRAPTIONDBG body anchor={} bounds={} com={} pos={} orient={}",
                self.position(), dbgBounds, dbgCom,
                this.sable$getPosition(1.0), this.sable$getOrientation(1.0));
        serverSubLevel.getPlot().addContraption(this);
        try {
            physics.getPipeline().add(this);
            this.aeronautics$registeredInPipeline = true;
        } catch (final IllegalStateException alreadyPresent) {
            dev.eriksonn.aeronautics.Aeronautics.LOGGER.info("CONTRAPTIONDBG pipeline add failed: {}", alreadyPresent.toString());
            this.aeronautics$registeredInPipeline = false;
        }
        this.aeronautics$registeredIn = serverSubLevel;
    }

    @Unique
    private void aeronautics$unregister() {
        final ServerSubLevel registered = this.aeronautics$registeredIn;
        if (registered == null) {
            return;
        }
        registered.getPlot().removeContraption(this);
        if (this.aeronautics$registeredInPipeline) {
            final SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.get(registered.getLevel());
            if (physics != null) {
                physics.getPipeline().remove(this);
            }
            this.aeronautics$registeredInPipeline = false;
        }
        this.aeronautics$registeredIn = null;
    }
}
