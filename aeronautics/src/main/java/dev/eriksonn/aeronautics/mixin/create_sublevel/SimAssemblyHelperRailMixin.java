package dev.eriksonn.aeronautics.mixin.create_sublevel;

import dev.eriksonn.aeronautics.compat.create.SubLevelRailCompat;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.simulated_team.simulated.util.SimAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A train on a ship being disassembled goes back into blocks inside the plot instead of being kicked into the world. */
@Mixin(SimAssemblyHelper.class)
public abstract class SimAssemblyHelperRailMixin {
    @Inject(method = "disassembleSubLevel", at = @At("HEAD"))
    private static void aeronautics$disassembleTrainsIntoPlot(final Level level, final SubLevel toDisassemble,
                                                              final BlockPos subLevelAnchor,
                                                              final BlockPos disassemblyGoal,
                                                              final Rotation rotation, final boolean playSound,
                                                              final CallbackInfo ci) {
        if (level instanceof final ServerLevel serverLevel) {
            SubLevelRailCompat.disassembleTrainsIntoSubLevel(serverLevel, toDisassemble);
        }
    }
}
