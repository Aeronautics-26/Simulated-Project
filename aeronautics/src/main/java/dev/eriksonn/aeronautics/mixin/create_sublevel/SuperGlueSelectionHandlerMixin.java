package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.client.content.contraptions.glue.SuperGlueSelectionHandler;
import dev.eriksonn.aeronautics.client.ShipGlueRemoval;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Left-click removal for super glue that rides a sub-level: Create's own selection only scans the world box. */
@Mixin(SuperGlueSelectionHandler.class)
public abstract class SuperGlueSelectionHandlerMixin {
    @Inject(method = "onMouseInput(Lnet/minecraft/client/Minecraft;Z)Z", at = @At("HEAD"), cancellable = true)
    private void aeronautics$removeShipGlue(final Minecraft mc, final boolean attack,
                                            final CallbackInfoReturnable<Boolean> cir) {
        if (attack && ShipGlueRemoval.tryRemove(mc)) {
            cir.setReturnValue(true);
        }
    }
}
