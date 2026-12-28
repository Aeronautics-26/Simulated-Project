package dev.eriksonn.aeronautics.mixin.create_sublevel;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.contraptions.render.ContraptionVisual;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Places a contraption's Flywheel visual through its sub-level's render pose. The visual otherwise translates by the raw
 * entity position, which for a contraption assembled on a ship is a plot coordinate millions of blocks away, and it
 * never applies the hull's rotation.
 */
@Mixin(ContraptionVisual.class)
public abstract class ContraptionVisualMixin {
    @Redirect(method = "setEmbeddingMatrices",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"))
    private void aeronautics$placeOnSubLevel(final PoseStack pose, final double x, final double y, final double z,
                                             @Local(argsOnly = true) final float partialTick) {
        final Entity visualised = ((AbstractEntityVisualAccessor) this).aeronautics$entity();
        if (!(visualised instanceof final AbstractContraptionEntity entity)) {
            pose.translate(x, y, z);
            return;
        }
        final SubLevel subLevel = Sable.HELPER.getContainingClient(entity.position());
        if (!(subLevel instanceof final ClientSubLevel clientSubLevel)) {
            pose.translate(x, y, z);
            return;
        }
        final Pose3dc renderPose = clientSubLevel.renderPose(partialTick);
        final Vec3 anchor = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        // The visual already subtracted its render origin, so only the sub-level's displacement is added here.
        final Vec3 displacement = renderPose.transformPosition(anchor).subtract(anchor);
        pose.translate(x + displacement.x, y + displacement.y, z + displacement.z);
        pose.rotate(new Quaternionf().set(renderPose.orientation()));
    }

    /**
     * Shader light is captured per section around the contraption. Create derives those sections from the entity's
     * bounding box, which on a ship is in plot space, so the light map pointed at the unlit plot region. Use the
     * hull-projected world box instead.
     */
    @Redirect(method = "checkAndUpdateLightSections",
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private AABB aeronautics$worldLightBounds(final AbstractContraptionEntity entity) {
        final AABB box = entity.getBoundingBox();
        final SubLevel subLevel = Sable.HELPER.getContainingClient(entity.position());
        if (subLevel instanceof final ClientSubLevel clientSubLevel) {
            return dev.eriksonn.aeronautics.client.PlotProjection.toWorld(clientSubLevel.renderPose(1.0f), box);
        }
        return box;
    }

    /**
     * Light for a contraption on a ship has to come from where the hull actually is. The inherited probe samples the
     * contraption's own plot coordinates, where the plot region is unlit, so the contraption turned out almost black.
     */
    protected int computePackedLight(final float partialTick) {
        final Entity entity = ((AbstractEntityVisualAccessor) this).aeronautics$entity();
        final Level level = entity.level();
        Vec3 probe = entity.getLightProbePosition(partialTick);
        final SubLevel subLevel = Sable.HELPER.getContainingClient(entity.position());
        if (subLevel instanceof final ClientSubLevel clientSubLevel) {
            probe = clientSubLevel.renderPose(partialTick).transformPosition(probe);
        }
        final BlockPos pos = BlockPos.containing(probe);
        final int blockLight = entity.isOnFire() ? 15 : level.getBrightness(LightLayer.BLOCK, pos);
        final int skyLight = level.getBrightness(LightLayer.SKY, pos);
        return LightCoordsUtil.pack(blockLight, skyLight);
    }
}
