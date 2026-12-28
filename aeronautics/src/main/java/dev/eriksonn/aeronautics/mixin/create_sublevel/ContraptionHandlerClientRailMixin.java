package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.client.content.contraptions.ContraptionHandlerClient;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.eriksonn.aeronautics.client.PlotProjection;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Right-click tracing for contraptions compared the world-space player ray with the contraption entity's plot-space
 * bounds and position, so clicking a block inside a train carriage (its controls) on a ship never hit the contraption.
 */
@Mixin(ContraptionHandlerClient.class)
public abstract class ContraptionHandlerClientRailMixin {
    private static Pose3dc aeronautics$subLevelPose(final AbstractContraptionEntity entity) {
        if (Sable.HELPER.getContaining(entity.level(), entity.position())
                instanceof final ClientSubLevel clientSubLevel) {
            final float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            return clientSubLevel.renderPose(partialTick);
        }
        return null;
    }

    @WrapOperation(method = "rightClickingOnContraptionsGetsHandledLocally",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB aeronautics$worldBoundingBox(final AbstractContraptionEntity entity,
                                                     final Operation<AABB> original) {
        final Pose3dc pose = aeronautics$subLevelPose(entity);
        if (pose == null) {
            return original.call(entity);
        }
        return PlotProjection.toWorld(pose, original.call(entity));
    }

    @WrapOperation(method = "rightClickingOnContraptionsGetsHandledLocally",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/client/content/contraptions/ContraptionHandlerClient;rayTraceContraption(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private static BlockHitResult aeronautics$rayTraceOnSubLevel(final Vec3 origin, final Vec3 target,
                                                                 final AbstractContraptionEntity entity,
                                                                 final Operation<BlockHitResult> original) {
        final Pose3dc pose = aeronautics$subLevelPose(entity);
        if (pose == null) {
            return original.call(origin, target, entity);
        }
        return original.call(pose.transformPositionInverse(origin), pose.transformPositionInverse(target), entity);
    }

    @WrapOperation(method = "rightClickingOnContraptionsGetsHandledLocally",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;toGlobalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aeronautics$hitPositionInWorld(final AbstractContraptionEntity entity, final Vec3 localPos,
                                                       final float partialTicks, final Operation<Vec3> original) {
        final Pose3dc pose = aeronautics$subLevelPose(entity);
        final Vec3 plotPos = original.call(entity, localPos, partialTicks);
        return pose == null ? plotPos : pose.transformPosition(plotPos);
    }

    @WrapOperation(method = "handleSpecialInteractions",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/trains/entity/CarriageContraptionEntity;toGlobalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aeronautics$wrenchHitPositionInWorld(final com.zurrtum.create.content.trains.entity.CarriageContraptionEntity entity,
                                                             final Vec3 localPos, final float partialTicks,
                                                             final Operation<Vec3> original) {
        final Pose3dc pose = aeronautics$subLevelPose(entity);
        final Vec3 plotPos = original.call(entity, localPos, partialTicks);
        return pose == null ? plotPos : pose.transformPosition(plotPos);
    }
}
