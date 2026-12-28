package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.client.catnip.ghostblock.GhostBlockParams;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the block a placement ghost is drawn at; the field is protected. */
@Mixin(GhostBlockParams.class)
public interface GhostBlockParamsAccessor {
    @Accessor("pos")
    BlockPos aeronautics$pos();
}
