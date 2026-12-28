package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.client.flywheel.lib.visual.AbstractEntityVisual;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the entity a Flywheel visual belongs to; the field lives in this superclass, not in the visual itself. */
@Mixin(AbstractEntityVisual.class)
public interface AbstractEntityVisualAccessor {
    @Accessor("entity")
    Entity aeronautics$entity();
}
