package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.client.flywheel.api.visualization.VisualizationContext;
import com.zurrtum.create.client.flywheel.lib.visual.AbstractVisual;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the protected state shared by every Flywheel visual without shadowing inherited fields. */
@Mixin(AbstractVisual.class)
public interface AbstractVisualAccessor {
    @Accessor("level")
    Level aeronautics$level();

    @Accessor("visualizationContext")
    VisualizationContext aeronautics$context();
}
