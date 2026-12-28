package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.AllHandle;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.eriksonn.aeronautics.compat.create.SubLevelRailCompat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Server-side distance checks for contraption interaction and controls were made in plot coordinates. */
@Mixin(AllHandle.class)
public abstract class AllHandleRailMixin {
    @WrapOperation(method = "onContraptionInteraction",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"))
    private static double aeronautics$contraptionDistanceInWorld(final ServerPlayer sender, final Entity target,
                                                                final Operation<Double> original) {
        if (target instanceof final AbstractContraptionEntity contraption) {
            return sender.position().distanceToSqr(SubLevelRailCompat.toWorld(contraption, target.position()));
        }
        return original.call(sender, target);
    }

    @WrapOperation(method = "onControlsInput",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;toGlobalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 aeronautics$controlsPositionInWorld(final AbstractContraptionEntity contraption,
                                                           final Vec3 localPos, final float partialTicks,
                                                           final Operation<Vec3> original) {
        return SubLevelRailCompat.toWorld(contraption, original.call(contraption, localPos, partialTicks));
    }
}
