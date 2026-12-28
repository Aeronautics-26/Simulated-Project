package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.catnip.ghostblock.GhostBlockParams;
import com.zurrtum.create.client.catnip.ghostblock.GhostBlockRenderer;
import com.zurrtum.create.client.catnip.ghostblock.GhostBlocks;
import dev.eriksonn.aeronautics.client.PlotProjection;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Placement previews (cogwheels, belts and the other Create placement helpers) are ghost blocks drawn at the target
 * block's raw position. On a sub-level that is a plot coordinate, so the ghost was drawn millions of blocks away; this
 * poses it through the hull like the outlines.
 */
@Mixin(GhostBlocks.class)
public abstract class GhostBlocksSubLevelMixin {
    @WrapOperation(method = "renderAll",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/client/catnip/ghostblock/GhostBlockRenderer;render(Lnet/minecraft/client/renderer/block/BlockStateModelSet;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/world/phys/Vec3;Lcom/zurrtum/create/client/catnip/ghostblock/GhostBlockParams;)V"))
    private static void aeronautics$renderGhostOnSubLevel(final GhostBlockRenderer ghost, final BlockStateModelSet modelSet,
                                                          final PoseStack ms, final SubmitNodeCollector queue,
                                                          final Vec3 camera, final GhostBlockParams params,
                                                          final Operation<Void> original) {
        final BlockPos pos = ((GhostBlockParamsAccessor) params).aeronautics$pos();
        if (pos == null || !PlotProjection.isPlot(new AABB(pos))) {
            original.call(ghost, modelSet, ms, queue, camera, params);
            return;
        }
        final float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final Pose3dc pose = PlotProjection.poseFor(pos.getX() + 0.5, pos.getZ() + 0.5, partialTick);
        if (pose == null) {
            original.call(ghost, modelSet, ms, queue, camera, params);
            return;
        }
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
            original.call(ghost, modelSet, ms, queue, localCamera, params);
        } finally {
            ms.popPose();
        }
    }
}
