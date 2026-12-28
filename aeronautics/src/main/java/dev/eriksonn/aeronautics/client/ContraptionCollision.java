package dev.eriksonn.aeronautics.client;

import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.ContraptionWorld;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Solid contraptions on ships. Sable resolves entity collisions against a sub-level's own voxels only, and a
 * contraption's blocks live inside the contraption, so a player would walk through one.
 * <p>
 * Three frames meet here: the player is in world space, the contraption's anchor and rotation are in the sub-level's
 * space, and its blocks are in the contraption's own grid. Create rotates a contraption about the centre of its anchor
 * block ({@code applyRotation(local - 0.5) + 0.5 + anchor}), so the mapping below follows exactly that.
 */
public final class ContraptionCollision {
    private static int debugTicks;

    public static void tick(final Minecraft minecraft) {
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || player.isSpectator() || player.noPhysics) {
            return;
        }
        debugTicks++;
        for (final Entity candidate : minecraft.level.entitiesForRendering()) {
            if (!(candidate instanceof final AbstractContraptionEntity contraption)
                    || contraption.isRemoved() || contraption.getContraption() == null) {
                continue;
            }
            if (!(Sable.HELPER.getContainingClient(contraption.position()) instanceof final ClientSubLevel subLevel)) {
                continue;
            }
            pushOut(subLevel, contraption, player);
        }
    }

    private static void pushOut(final ClientSubLevel subLevel, final AbstractContraptionEntity contraption,
                                final LocalPlayer player) {
        final ContraptionWorld world = contraption.getContraption().getContraptionWorld();
        if (world == null) {
            return;
        }
        final Pose3dc hullPose = subLevel.renderPose(1.0f);
        final Vec3 anchor = contraption.position();
        final AABB localBox = toLocalBox(hullPose, contraption, player.getBoundingBox(), anchor);

        double pushX = 0, pushY = 0, pushZ = 0;
        boolean collided = false;
        final BlockPos min = BlockPos.containing(localBox.minX, localBox.minY, localBox.minZ);
        final BlockPos max = BlockPos.containing(localBox.maxX, localBox.maxY, localBox.maxZ);
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int y = min.getY(); y <= max.getY(); y++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    final BlockPos pos = new BlockPos(x, y, z);
                    final BlockState state = world.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    final VoxelShape shape = state.getCollisionShape(world, pos);
                    if (shape.isEmpty()) {
                        continue;
                    }
                    for (final AABB blockBox : shape.toAabbs()) {
                        final AABB local = blockBox.move(x, y, z);
                        if (!local.intersects(localBox)) {
                            continue;
                        }
                        collided = true;
                        final double dxMin = localBox.maxX - local.minX;
                        final double dxMax = local.maxX - localBox.minX;
                        final double dyMin = localBox.maxY - local.minY;
                        final double dyMax = local.maxY - localBox.minY;
                        final double dzMin = localBox.maxZ - local.minZ;
                        final double dzMax = local.maxZ - localBox.minZ;
                        final double bestX = dxMin < dxMax ? -dxMin : dxMax;
                        final double bestY = dyMin < dyMax ? -dyMin : dyMax;
                        final double bestZ = dzMin < dzMax ? -dzMin : dzMax;
                        final double ax = Math.abs(bestX), ay = Math.abs(bestY), az = Math.abs(bestZ);
                        if (ay <= ax && ay <= az) {
                            pushY = Math.abs(pushY) > Math.abs(bestY) ? pushY : bestY;
                        } else if (ax <= az) {
                            pushX = Math.abs(pushX) > Math.abs(bestX) ? pushX : bestX;
                        } else {
                            pushZ = Math.abs(pushZ) > Math.abs(bestZ) ? pushZ : bestZ;
                        }
                    }
                }
            }
        }
        if (debugTicks % 40 == 0) {
            dev.eriksonn.aeronautics.Aeronautics.LOGGER.info(
                    "COLLISIONDBG anchor={} localBox={} collided={} push=({},{},{})", anchor, localBox, collided,
                    pushX, pushY, pushZ);
        }
        if (!collided) {
            return;
        }

        // Contraption grid -> hull space -> world. Directions need only the rotations.
        final Vec3 hullPush = contraption.applyRotation(new Vec3(pushX, pushY, pushZ), 1.0f);
        final Vec3 worldPush = hullPose.transformNormal(hullPush);
        if (worldPush.lengthSqr() < 1.0E-6) {
            return;
        }
        player.setPos(player.getX() + worldPush.x, player.getY() + worldPush.y, player.getZ() + worldPush.z);
        if (worldPush.y > 0) {
            player.setOnGround(true);
            player.fallDistance = 0;
            final Vec3 motion = player.getDeltaMovement();
            if (motion.y < 0) {
                player.setDeltaMovement(motion.x, 0, motion.z);
            }
        }
    }

    /** Player box in the contraption's block grid, through the hull pose and Create's anchor-centre rotation. */
    private static AABB toLocalBox(final Pose3dc hullPose, final AbstractContraptionEntity contraption,
                                   final AABB worldBox, final Vec3 anchor) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int corner = 0; corner < 8; corner++) {
            final Vec3 worldPoint = new Vec3(
                    (corner & 1) == 0 ? worldBox.minX : worldBox.maxX,
                    (corner & 2) == 0 ? worldBox.minY : worldBox.maxY,
                    (corner & 4) == 0 ? worldBox.minZ : worldBox.maxZ);
            final Vec3 hullPoint = hullPose.transformPositionInverse(worldPoint);
            final Vec3 local = contraption
                    .reverseRotation(hullPoint.subtract(0.5, 0.5, 0.5).subtract(anchor), 1.0f)
                    .add(0.5, 0.5, 0.5);
            minX = Math.min(minX, local.x);
            minY = Math.min(minY, local.y);
            minZ = Math.min(minZ, local.z);
            maxX = Math.max(maxX, local.x);
            maxY = Math.max(maxY, local.y);
            maxZ = Math.max(maxZ, local.z);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private ContraptionCollision() {}
}
