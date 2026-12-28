package dev.eriksonn.aeronautics.client;

import com.zurrtum.create.content.contraptions.glue.SuperGlueEntity;
import com.zurrtum.create.content.contraptions.glue.SuperGlueItem;
import com.zurrtum.create.infrastructure.packet.c2s.SuperGlueRemovalPacket;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Create picks the super glue to remove with a ray against entities near the player's world box. A glue entity riding a
 * Sable sub-level lives in plot coordinates, so the ray never meets it. This finds it by projecting its box through
 * the hull pose and sends the same removal packet Create sends.
 */
public final class ShipGlueRemoval {
    public static boolean tryRemove(final Minecraft mc) {
        final LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !player.mayBuild()
                || !(player.getMainHandItem().getItem() instanceof SuperGlueItem)) {
            return false;
        }
        final double range = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) + 1;
        final Vec3 origin = player.getEyePosition();
        final Vec3 target = origin.add(player.getLookAngle().scale(range));
        final float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        SuperGlueEntity selected = null;
        Vec3 selectedHit = null;
        double bestDistance = Double.MAX_VALUE;
        for (final Entity candidate : mc.level.entitiesForRendering()) {
            if (!(candidate instanceof final SuperGlueEntity glue) || !glue.isAlive()) {
                continue;
            }
            final Pose3dc pose = gluePose(mc, glue, partialTick);
            if (pose == null) {
                continue;
            }
            final AABB worldBox = PlotProjection.toWorld(pose, glue.getBoundingBox());
            final var clip = worldBox.clip(origin, target);
            if (clip.isEmpty()) {
                continue;
            }
            final double distance = clip.get().distanceToSqr(origin);
            if (distance < bestDistance) {
                bestDistance = distance;
                selected = glue;
                selectedHit = clip.get();
            }
        }
        if (selected == null || selectedHit == null) {
            return false;
        }
        player.connection.send(new SuperGlueRemovalPacket(selected.getId(), BlockPos.containing(selectedHit)));
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        return true;
    }

    private static Pose3dc gluePose(final Minecraft mc, final SuperGlueEntity glue, final float partialTick) {
        if (!(Sable.HELPER.getContainingClient(glue.position()) instanceof final ClientSubLevel subLevel)) {
            return null;
        }
        return subLevel.renderPose(partialTick);
    }

    private ShipGlueRemoval() {}
}
