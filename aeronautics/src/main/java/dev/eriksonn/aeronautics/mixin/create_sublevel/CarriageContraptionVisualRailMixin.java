package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.trains.bogey.BogeyVisual;
import com.zurrtum.create.client.content.trains.entity.CarriageContraptionVisual;
import com.zurrtum.create.content.trains.entity.CarriageContraptionEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.compatibility.create.flywheel.SubLevelFlywheelEmbeddings;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bogeys of a carriage are Flywheel visuals of their own, created in the root context (not the contraption embedding)
 * and posed by CarriageContraptionVisual.animate with the raw entity position. On a sub-level that position is a plot
 * coordinate, so the wheels were drawn millions of blocks away from the ship and never appeared. Pose them through
 * the hull's render pose like the carriage body (ContraptionVisualMixin), and give them a packed light fallback.
 */
@Mixin(CarriageContraptionVisual.class)
public abstract class CarriageContraptionVisualRailMixin {
    @WrapOperation(method = "animate",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;translate(Lorg/joml/Vector3fc;)Lorg/joml/Matrix4f;"))
    private Matrix4f aeronautics$placeBogeysOnSubLevel(final Matrix4f matrix, final Vector3fc offset,
                                                       final Operation<Matrix4f> original,
                                                       @Local(argsOnly = true) final float partialTick) {
        final Entity visualised = ((AbstractEntityVisualAccessor) this).aeronautics$entity();
        if (!(visualised instanceof final CarriageContraptionEntity entity)) {
            return original.call(matrix, offset);
        }
        final ClientSubLevel subLevel = Sable.HELPER.getContaining(entity.level(), entity.position())
                instanceof final ClientSubLevel clientSubLevel ? clientSubLevel : null;
        if (subLevel == null) {
            return original.call(matrix, offset);
        }
        final Pose3dc renderPose = subLevel.renderPose(partialTick);
        final Vec3 anchor = new Vec3(
                Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        final Vec3 displacement = renderPose.transformPosition(anchor).subtract(anchor);
        final Matrix4f result = original.call(matrix,
                new Vector3f(offset.x() + (float) displacement.x, offset.y() + (float) displacement.y,
                        offset.z() + (float) displacement.z));
        result.rotate(new Quaternionf().set(renderPose.orientation()));
        return result;
    }

    @WrapOperation(method = "animate",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/client/content/trains/bogey/BogeyVisual;update(Lnet/minecraft/nbt/CompoundTag;FLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void aeronautics$lightBogeysOnSubLevel(final BogeyVisual visual, final CompoundTag data,
                                                   final float wheelAngle, final PoseStack poseStack,
                                                   final Operation<Void> original,
                                                   @Local(argsOnly = true) final float partialTick) {
        original.call(visual, data, wheelAngle, poseStack);
        final Entity visualised = ((AbstractEntityVisualAccessor) this).aeronautics$entity();
        if (visualised == null) {
            return;
        }
        final BlockPos probe = BlockPos.containing(visualised.getLightProbePosition(partialTick));
        if (Sable.HELPER.getContaining(visualised.level(), probe) == null) {
            return;
        }
        final int light = SubLevelFlywheelEmbeddings.scaleLight(visualised.level(), probe,
                LightCoordsUtil.getLightCoords(visualised.level(), probe));
        visual.updateLight(light);
    }
}
