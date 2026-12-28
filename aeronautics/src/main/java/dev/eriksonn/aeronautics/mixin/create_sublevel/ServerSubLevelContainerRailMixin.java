package dev.eriksonn.aeronautics.mixin.create_sublevel;

import dev.eriksonn.aeronautics.compat.create.SubLevelRailCompat;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes rail graph nodes and trains living in a sub-level's plot when the sub-level is deleted. */
@Mixin(ServerSubLevelContainer.class)
public abstract class ServerSubLevelContainerRailMixin {
    @Inject(method = "removeSubLevel(IILdev/ryanhcode/sable/sublevel/storage/SubLevelRemovalReason;)V", at = @At("HEAD"))
    private void aeronautics$cleanupRailsOnRemove(final int x, final int z, final SubLevelRemovalReason reason,
                                                   final CallbackInfo ci) {
        if (reason != SubLevelRemovalReason.REMOVED) {
            return;
        }
        final ServerSubLevelContainer self = (ServerSubLevelContainer) (Object) this;
        final SubLevel subLevel = self.getSubLevel(x, z);
        final ServerLevel level = self.getLevel();
        if (subLevel != null && level != null) {
            SubLevelRailCompat.cleanupRemovedSubLevel(level, subLevel);
        }
    }
}
