package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.zurrtum.create.client.content.trains.track.TrackVisual;
import com.zurrtum.create.client.flywheel.lib.instance.TransformedInstance;
import com.zurrtum.create.catnip.data.Couple;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.compatibility.create.flywheel.SubLevelFlywheelEmbeddings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.List;

/**
 * TrackVisual is a ShaderLightVisual whose instances carry no packed light: on the ground Flywheel's shader light
 * reads the sections TrackVisual requests, but on a sub-level those sections are plot coordinates while the shader
 * looks up the ship's world coordinates, so the lookup misses and the curved rails render black. Give the instances
 * the plot's packed light (sky part scaled like the terrain), as Sable does for embedded block entity visuals.
 */
@Mixin(TrackVisual.class)
public abstract class TrackVisualRailMixin {
    private static final Field VISUALS = aeronautics$field(TrackVisual.class, "visuals");
    private static final Class<?> BEZIER_VISUAL = aeronautics$inner("com.zurrtum.create.client.content.trains.track.TrackVisual$BezierTrackVisual");
    private static final Class<?> GIRDER_VISUAL = aeronautics$inner("com.zurrtum.create.client.content.trains.track.TrackVisual$BezierTrackVisual$GirderVisual");
    private static final Field TIES = aeronautics$field(BEZIER_VISUAL, "ties");
    private static final Field LEFT = aeronautics$field(BEZIER_VISUAL, "left");
    private static final Field RIGHT = aeronautics$field(BEZIER_VISUAL, "right");
    private static final Field GIRDER = aeronautics$field(BEZIER_VISUAL, "girder");
    private static final Field BEAMS = aeronautics$field(GIRDER_VISUAL, "beams");
    private static final Field BEAM_CAPS = aeronautics$field(GIRDER_VISUAL, "beamCaps");

    @Shadow
    protected BlockPos pos;

    private static Class<?> aeronautics$inner(final String name) {
        try {
            return Class.forName(name);
        } catch (final ClassNotFoundException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static Field aeronautics$field(final Class<?> owner, final String name) {
        try {
            final Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (final NoSuchFieldException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    @Inject(method = "collectConnections", at = @At("RETURN"))
    private void aeronautics$lightCurvesOnSubLevel(final CallbackInfo ci) {
        final Level level = ((AbstractVisualAccessor) this).aeronautics$level();
        if (Sable.HELPER.getContaining(level, this.pos) == null) {
            return;
        }
        final Vec3i origin = ((AbstractVisualAccessor) this).aeronautics$context().renderOrigin();
        try {
            for (final Object bezier : (List<?>) VISUALS.get(this)) {
                aeronautics$light((TransformedInstance[]) TIES.get(bezier), level, origin);
                aeronautics$light((TransformedInstance[]) LEFT.get(bezier), level, origin);
                aeronautics$light((TransformedInstance[]) RIGHT.get(bezier), level, origin);
                final Object girder = GIRDER.get(bezier);
                if (girder != null) {
                    final Couple<?> beams = (Couple<?>) BEAMS.get(girder);
                    aeronautics$light((TransformedInstance[]) beams.getFirst(), level, origin);
                    aeronautics$light((TransformedInstance[]) beams.getSecond(), level, origin);
                    final Couple<?> caps = (Couple<?>) BEAM_CAPS.get(girder);
                    aeronautics$light((TransformedInstance[]) ((Couple<?>) caps.getFirst()).getFirst(), level, origin);
                    aeronautics$light((TransformedInstance[]) ((Couple<?>) caps.getFirst()).getSecond(), level, origin);
                    aeronautics$light((TransformedInstance[]) ((Couple<?>) caps.getSecond()).getFirst(), level, origin);
                    aeronautics$light((TransformedInstance[]) ((Couple<?>) caps.getSecond()).getSecond(), level, origin);
                }
            }
        } catch (final IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @Unique
    private static void aeronautics$light(final TransformedInstance[] instances, final Level level, final Vec3i origin) {
        if (instances == null) {
            return;
        }
        for (final TransformedInstance instance : instances) {
            if (instance == null) {
                continue;
            }
            final BlockPos lightPos = new BlockPos(
                    (int) Math.floor(origin.getX() + instance.pose.m30()),
                    (int) Math.floor(origin.getY() + instance.pose.m31()),
                    (int) Math.floor(origin.getZ() + instance.pose.m32()));
            final int light = SubLevelFlywheelEmbeddings.scaleLight(level, lightPos,
                    LightCoordsUtil.getLightCoords(level, lightPos));
            instance.light(light);
            instance.setChanged();
        }
    }
}
