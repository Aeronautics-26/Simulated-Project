package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.content.trains.track.ITrackBlock;
import dev.eriksonn.aeronautics.compat.create.SubLevelRailCompat;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sable moves blocks with onPlace suppressed and raw chunk writes, so Create's TrackBlock never schedules its
 * registration tick at the new plot position and its old graph nodes are never removed. Move the tracks in the rail
 * graph together with the blocks.
 */
@Mixin(SubLevelAssemblyHelper.class)
public abstract class SubLevelAssemblyHelperRailMixin {
    @Unique
    private static final ThreadLocal<Map<BlockPos, BlockState>> aeronautics$oldTracks =
            ThreadLocal.withInitial(LinkedHashMap::new);

    @Inject(method = "moveBlocks", at = @At("HEAD"))
    private static void aeronautics$captureTracks(final ServerLevel level,
                                                  final SubLevelAssemblyHelper.AssemblyTransform transform,
                                                  final Iterable<BlockPos> blocks, final CallbackInfo ci) {
        final Map<BlockPos, BlockState> old = new LinkedHashMap<>();
        for (final BlockPos pos : blocks) {
            final BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ITrackBlock) {
                old.put(pos.immutable(), state);
            }
        }
        aeronautics$oldTracks.set(old);
    }

    @Inject(method = "moveBlocks", at = @At("RETURN"))
    private static void aeronautics$registerMovedTracks(final ServerLevel level,
                                                        final SubLevelAssemblyHelper.AssemblyTransform transform,
                                                        final Iterable<BlockPos> blocks, final CallbackInfo ci) {
        final Map<BlockPos, BlockState> old = aeronautics$oldTracks.get();
        aeronautics$oldTracks.remove();
        if (old.isEmpty()) {
            return;
        }
        final List<SubLevelRailCompat.TrackMove> moves = new ArrayList<>();
        for (final Map.Entry<BlockPos, BlockState> entry : old.entrySet()) {
            final BlockPos newPos = transform.apply(entry.getKey());
            if (level.getBlockState(newPos).getBlock() instanceof ITrackBlock) {
                moves.add(new SubLevelRailCompat.TrackMove(entry.getKey(), entry.getValue(), newPos));
            }
        }
        SubLevelRailCompat.onTracksMoved(level, moves);
    }
}
