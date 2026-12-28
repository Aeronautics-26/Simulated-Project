package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.catnip.outliner.AABBOutline;
import com.zurrtum.create.client.catnip.outliner.BlockClusterOutline;
import com.zurrtum.create.client.catnip.outliner.LineOutline;
import com.zurrtum.create.client.catnip.outliner.Outline;
import com.zurrtum.create.client.catnip.outliner.Outliner;
import dev.eriksonn.aeronautics.client.PlotProjection;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.simulated_team.simulated.client.SubLevelAABBOutline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.lang.reflect.Field;

/**
 * Submits every plot-space outline (glue, schematics, sensors, rail placement preview lines and clusters, anything
 * through the Outliner) under its sub-level's render pose, with the render's own partial tick, so it turns and moves
 * with the hull. {@link SubLevelAABBOutline} already applies the pose itself and is left alone.
 */
@Mixin(Outliner.class)
public abstract class OutlinerSubLevelMixin {
    private static final Field LINE_START = findField(LineOutline.class, "start");
    private static final Field LINE_END = findField(LineOutline.class, "end");
    private static final Field CLUSTER = findField(BlockClusterOutline.class, "cluster");
    private static final Field CLUSTER_ANCHOR = findField(CLUSTER.getType(), "anchor");

    private static Field findField(final Class<?> owner, final String name) {
        try {
            final Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (final NoSuchFieldException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    @WrapOperation(method = {"submitOutlines", "lambda$submitOutlines$0"},
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/client/catnip/outliner/Outline;submit(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/world/phys/Vec3;F)V"))
    private static void aeronautics$submitWithSubLevelPose(final Outline outline, final Minecraft mc, final PoseStack ms,
                                                           final SubmitNodeCollector queue, final Vec3 camera,
                                                           final float partialTick, final Operation<Void> original) {
        if (outline instanceof SubLevelAABBOutline) {
            original.call(outline, mc, ms, queue, camera, partialTick);
            return;
        }
        if (outline instanceof final AABBOutline aabb) {
            if (!PlotProjection.isPlot(aabb.getBounds())) {
                original.call(outline, mc, ms, queue, camera, partialTick);
                return;
            }
            final Vec3 centre = aabb.getBounds().getCenter();
            submitWithPose(outline, mc, ms, queue, camera, partialTick,
                    PlotProjection.poseFor(centre.x, centre.z, partialTick), original);
            return;
        }
        if (outline instanceof LineOutline) {
            try {
                final Vector3d start = (Vector3d) LINE_START.get(outline);
                final Vector3d end = (Vector3d) LINE_END.get(outline);
                if (PlotProjection.isPlot(start.x, start.z) || PlotProjection.isPlot(end.x, end.z)) {
                    submitWithPose(outline, mc, ms, queue, camera, partialTick,
                            PlotProjection.poseFor(start.x, start.z, partialTick), original);
                    return;
                }
            } catch (final IllegalAccessException ignored) {
                // fall through to the plain submission
            }
        }
        if (outline instanceof BlockClusterOutline) {
            try {
                final Object cluster = CLUSTER.get(outline);
                final BlockPos anchor = cluster == null ? null : (BlockPos) CLUSTER_ANCHOR.get(cluster);
                if (anchor != null && PlotProjection.isPlot(new AABB(anchor))) {
                    submitWithPose(outline, mc, ms, queue, camera, partialTick,
                            PlotProjection.poseFor(anchor.getX() + 0.5, anchor.getZ() + 0.5, partialTick), original);
                    return;
                }
            } catch (final IllegalAccessException ignored) {
                // fall through to the plain submission
            }
        }
        original.call(outline, mc, ms, queue, camera, partialTick);
    }

    private static void submitWithPose(final Outline outline, final Minecraft mc, final PoseStack ms,
                                       final SubmitNodeCollector queue, final Vec3 camera, final float partialTick,
                                       final Pose3dc pose, final Operation<Void> original) {
        if (pose == null) {
            original.call(outline, mc, ms, queue, camera, partialTick);
            return;
        }
        // Same construction as SubLevelAABBOutline: work in doubles around the hull's rotation point so the plot
        // coordinates (millions of blocks) never reach a float matrix, which is what made the outline jitter.
        final Vec3 localCamera = pose.transformPositionInverse(camera);
        final Vector3dc position = pose.position();
        final Vector3dc rotationPoint = pose.rotationPoint();
        final Vector3dc scale = pose.scale();
        ms.pushPose();
        try {
            ms.translate(position.x() - camera.x, position.y() - camera.y, position.z() - camera.z);
            ms.rotate(new Quaternionf().set(pose.orientation()));
            ms.translate(-(rotationPoint.x() - localCamera.x), -(rotationPoint.y() - localCamera.y),
                    -(rotationPoint.z() - localCamera.z));
            ms.scale((float) scale.x(), (float) scale.y(), (float) scale.z());
            original.call(outline, mc, ms, queue, localCamera, partialTick);
        } finally {
            ms.popPose();
        }
    }
}
