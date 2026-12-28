package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.AllHandle;
import com.zurrtum.create.infrastructure.packet.c2s.SuperGlueRemovalPacket;
import dev.ryanhcode.sable.Sable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The super glue removal range check compares the player with the glue's plot position, which is millions of blocks
 * away for glue riding a ship, so the server dropped every removal. Measure with Sable's sub-level aware distance.
 */
@Mixin(AllHandle.class)
public abstract class SuperGlueRemovalMixin {
    @Redirect(method = "onSuperGlueRemoval",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private static double aeronautics$distanceWithSubLevels(final ServerPlayer player, final Vec3 position) {
        return Sable.HELPER.distanceSquaredWithSubLevels(player.level(), player.position(), position);
    }
}
