package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.content.trains.entity.CarriageContraptionEntity;
import dev.eriksonn.aeronautics.compat.create.SubLevelRailCompat;
import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The controls distance check compared the train's plot-space control position with the player in world space. */
@Mixin(CarriageContraptionEntity.class)
public abstract class CarriageContraptionEntityRailMixin {
    @WrapOperation(method = "control",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;closerThan(Lnet/minecraft/core/Position;D)Z"))
    private boolean aeronautics$controlDistanceInWorld(final Vec3 plotPos, final Position playerPos,
                                                       final double distance, final Operation<Boolean> original) {
        return original.call(SubLevelRailCompat.toWorld((CarriageContraptionEntity) (Object) this, plotPos),
                playerPos, distance);
    }
}
