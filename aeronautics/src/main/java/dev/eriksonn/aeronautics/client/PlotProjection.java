package dev.eriksonn.aeronautics.client;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Sub-level block entities report plot coordinates (millions of blocks away). Anything Create draws for such a position
 * has to go through the owning sub-level's render pose: outlines are posed at submit time with the current partial
 * tick, so they turn and follow the hull exactly.
 */
public final class PlotProjection {
    private static final double PLOT_FLOOR = 1_000_000;

    public static boolean isPlot(final AABB bounds) {
        return Math.abs(bounds.minX) >= PLOT_FLOOR || Math.abs(bounds.maxX) >= PLOT_FLOOR
                || Math.abs(bounds.minZ) >= PLOT_FLOOR || Math.abs(bounds.maxZ) >= PLOT_FLOOR;
    }

    public static boolean isPlot(final Vec3 point) {
        return Math.abs(point.x) >= PLOT_FLOOR || Math.abs(point.z) >= PLOT_FLOOR;
    }

    public static boolean isPlot(final double x, final double z) {
        return Math.abs(x) >= PLOT_FLOOR || Math.abs(z) >= PLOT_FLOOR;
    }

    /** Render pose of the sub-level whose plot contains the point, or null when it is not on one. */
    public static Pose3dc poseFor(final double x, final double z, final float partialTick) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        final SubLevelContainer container = SubLevelContainer.getContainer(minecraft.level);
        if (container == null) {
            return null;
        }
        final int chunkX = ((int) Math.floor(x)) >> 4;
        final int chunkZ = ((int) Math.floor(z)) >> 4;
        for (final SubLevel subLevel : container.getAllSubLevels()) {
            if (!(subLevel instanceof final ClientSubLevel clientSubLevel)) {
                continue;
            }
            final ChunkPos min = subLevel.getPlot().getChunkMin();
            final ChunkPos max = subLevel.getPlot().getChunkMax();
            if (chunkX < min.x() || chunkX > max.x() || chunkZ < min.z() || chunkZ > max.z()) {
                continue;
            }
            return clientSubLevel.renderPose(partialTick);
        }
        return null;
    }

    /** Axis-aligned world bounds of a plot-space box through the hull pose. */
    public static AABB toWorld(final Pose3dc pose, final AABB bounds) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int corner = 0; corner < 8; corner++) {
            final Vec3 point = new Vec3(
                    (corner & 1) == 0 ? bounds.minX : bounds.maxX,
                    (corner & 2) == 0 ? bounds.minY : bounds.maxY,
                    (corner & 4) == 0 ? bounds.minZ : bounds.maxZ);
            final Vec3 world = pose.transformPosition(point);
            minX = Math.min(minX, world.x);
            minY = Math.min(minY, world.y);
            minZ = Math.min(minZ, world.z);
            maxX = Math.max(maxX, world.x);
            maxY = Math.max(maxY, world.y);
            maxZ = Math.max(maxZ, world.z);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private PlotProjection() {}
}
