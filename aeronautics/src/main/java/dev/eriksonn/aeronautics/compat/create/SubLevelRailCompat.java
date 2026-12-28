package dev.eriksonn.aeronautics.compat.create;

import com.zurrtum.create.Create;
import com.zurrtum.create.content.trains.GlobalRailwayManager;
import com.zurrtum.create.content.trains.entity.Carriage;
import com.zurrtum.create.content.trains.entity.CarriageContraptionEntity;
import com.zurrtum.create.content.trains.entity.Train;
import com.zurrtum.create.content.trains.entity.TravellingPoint;
import com.zurrtum.create.content.trains.graph.TrackGraph;
import com.zurrtum.create.content.trains.graph.TrackGraphHelper;
import com.zurrtum.create.content.trains.graph.TrackNode;
import com.zurrtum.create.content.trains.graph.TrackNodeLocation;
import com.zurrtum.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.zurrtum.create.content.trains.station.GlobalStation;
import com.zurrtum.create.content.trains.track.ITrackBlock;
import com.zurrtum.create.content.trains.track.TrackPropagator;
import com.zurrtum.create.infrastructure.packet.s2c.RemoveTrainPacket;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Create's rail graph, stations and trains work in block coordinates. On a Sable sub-level the blocks live in the
 * plot's coordinates, so moving a structure into or out of a plot has to move its tracks in the rail graph as well;
 * otherwise the station sees no graph node at the plot coordinates and never assembles a train. Trains and graph
 * nodes of a ship also have to go when the ship itself is removed.
 */
public final class SubLevelRailCompat {
    public record TrackMove(BlockPos oldPos, BlockState oldState, BlockPos newPos) {}

    private SubLevelRailCompat() {}

    public static @Nullable SubLevel subLevelOf(final Entity entity) {
        return Sable.HELPER.getContaining(entity.level(), entity.position());
    }

    /** Plot-space position of a point local to this entity's coordinate frame, in world space. */
    public static Vec3 toWorld(final Entity entity, final Vec3 localPos) {
        final SubLevel subLevel = subLevelOf(entity);
        return subLevel == null ? localPos : subLevel.logicalPose().transformPosition(localPos);
    }

    /** World-space point in the coordinate frame of the entity (its sub-level's plot when it rides one). */
    public static Vec3 toLocal(final Entity entity, final Vec3 worldPos) {
        final SubLevel subLevel = subLevelOf(entity);
        return subLevel == null ? worldPos : subLevel.logicalPose().transformPositionInverse(worldPos);
    }

    /** Tracks whose blocks were just moved by Sable's assembly helper. */
    public static void onTracksMoved(final ServerLevel level, final List<TrackMove> moves) {
        if (moves.isEmpty()) {
            return;
        }
        final GlobalRailwayManager railways = Create.RAILWAYS;
        final List<BlockPos> newPositions = new ArrayList<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (final TrackMove move : moves) {
            minX = Math.min(minX, move.oldPos().getX());
            minY = Math.min(minY, move.oldPos().getY());
            minZ = Math.min(minZ, move.oldPos().getZ());
            maxX = Math.max(maxX, move.oldPos().getX());
            maxY = Math.max(maxY, move.oldPos().getY());
            maxZ = Math.max(maxZ, move.oldPos().getZ());
            TrackPropagator.onRailRemoved(level, move.oldPos(), move.oldState());
            newPositions.add(move.newPos());
        }
        // Curved tracks need their block entity to report both curve ends, and it is already gone by now;
        // drop any node left behind around the old positions.
        pruneStaleNodes(level, minX - 2, minY - 2, minZ - 2, maxX + 2, maxY + 2, maxZ + 2, false);
        registerTracks(level, newPositions);
        railways.markTracksDirty();
    }

    /** Registers every track block in a sub-level's plot that is missing from the rail graph (world load). */
    public static void reconcileLoadedSubLevels(final MinecraftServer server) {
        for (final ServerLevel level : server.getAllLevels()) {
            pruneStaleNodes(level, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
                    Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, true);
            final SubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) {
                continue;
            }
            for (final SubLevel subLevel : new ArrayList<>(container.getAllSubLevels())) {
                if (!(subLevel instanceof ServerSubLevel)) {
                    continue;
                }
                final BoundingBox3ic bounds = subLevel.getPlot().getBoundingBox();
                if (isEmpty(bounds)) {
                    continue;
                }
                final List<BlockPos> positions = new ArrayList<>();
                for (final BlockPos pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(),
                        bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
                    if (level.getBlockState(pos).getBlock() instanceof ITrackBlock) {
                        positions.add(pos.immutable());
                    }
                }
                registerTracks(level, positions);
            }
            Create.RAILWAYS.markTracksDirty();
        }
    }

    /** Removes the rail graph nodes and trains that lived inside a sub-level being deleted. */
    public static void cleanupRemovedSubLevel(final ServerLevel level, final SubLevel subLevel) {
        final BoundingBox3ic bounds = subLevel.getPlot().getBoundingBox();
        if (isEmpty(bounds)) {
            return;
        }
        final GlobalRailwayManager railways = Create.RAILWAYS;
        for (final Train train : trainsIn(level, bounds)) {
            final GlobalStation station = train.getCurrentStation();
            if (station != null) {
                station.cancelReservation(train);
            }
            train.carriages.forEach(carriage -> carriage.forEachPresentEntity(entity -> {
                if (!entity.isRemoved()) {
                    entity.ejectPassengers();
                    entity.discard();
                }
            }));
            railways.removeTrain(train.id);
            if (level.getServer() != null) {
                level.getServer().getPlayerList().broadcastAll(new RemoveTrainPacket(train));
            }
        }
        removeGraphNodesIn(level, bounds);
        railways.markTracksDirty();
    }

    /** Puts trains riding a sub-level back into blocks inside the plot before the sub-level is disassembled. */
    public static void disassembleTrainsIntoSubLevel(final ServerLevel level, final SubLevel subLevel) {
        final BoundingBox3ic bounds = subLevel.getPlot().getBoundingBox();
        if (isEmpty(bounds)) {
            return;
        }
        final GlobalRailwayManager railways = Create.RAILWAYS;
        for (final Train train : trainsIn(level, bounds)) {
            final GlobalStation station = train.getCurrentStation();
            if (station != null) {
                station.cancelReservation(train);
            }
            for (final Carriage carriage : train.carriages) {
                final CarriageContraptionEntity entity = carriage.anyAvailableEntity();
                if (entity == null || entity.isRemoved()) {
                    continue;
                }
                if (!contains(bounds, entity.position())) {
                    continue;
                }
                final List<Entity> passengers = new ArrayList<>(entity.getPassengers());
                for (final Entity passenger : passengers) {
                    passenger.stopRiding();
                    if (Sable.HELPER.getContaining(level, passenger.position()) == subLevel) {
                        final Vec3 world = subLevel.logicalPose().transformPosition(passenger.position());
                        passenger.teleportTo(world.x, world.y, world.z);
                    }
                }
                entity.disassemble();
            }
            railways.removeTrain(train.id);
            if (level.getServer() != null) {
                level.getServer().getPlayerList().broadcastAll(new RemoveTrainPacket(train));
            }
        }
    }

    private static List<Train> trainsIn(final ServerLevel level, final BoundingBox3ic bounds) {
        final List<Train> trains = new ArrayList<>();
        for (final Train train : new ArrayList<>(Create.RAILWAYS.trains.values())) {
            boolean inside = false;
            for (final Carriage carriage : train.carriages) {
                final CarriageContraptionEntity entity = carriage.anyAvailableEntity();
                if (entity != null && entity.level() == level && contains(bounds, entity.position())) {
                    inside = true;
                    break;
                }
            }
            if (!inside && train.graph != null) {
                for (final Carriage carriage : train.carriages) {
                    for (final TravellingPoint point : List.of(carriage.getLeadingPoint(), carriage.getTrailingPoint())) {
                        if (point.node1 == null || point.edge == null
                                || !level.dimension().equals(point.node1.getLocation().getDimension())) {
                            continue;
                        }
                        if (contains(bounds, point.getPosition(train.graph))) {
                            inside = true;
                            break;
                        }
                    }
                    if (inside) {
                        break;
                    }
                }
            }
            if (inside) {
                trains.add(train);
            }
        }
        return trains;
    }

    private static void removeGraphNodesIn(final ServerLevel level, final BoundingBox3ic bounds) {
        final GlobalRailwayManager railways = Create.RAILWAYS;
        for (final TrackGraph graph : new ArrayList<>(railways.trackNetworks.values())) {
            final List<TrackNodeLocation> inside = new ArrayList<>();
            for (final TrackNodeLocation location : new ArrayList<>(graph.getNodes())) {
                if (!level.dimension().equals(location.getDimension())) {
                    continue;
                }
                if (contains(bounds, location.getLocation())) {
                    inside.add(location);
                }
            }
            for (final TrackNodeLocation location : inside) {
                final TrackNode node = graph.locateNode(location);
                if (node == null) {
                    continue;
                }
                if (graph.removeNode(level, location)) {
                    railways.sync.nodeRemoved(graph, node);
                }
            }
            if (graph.isEmpty() && railways.trackNetworks.containsKey(graph.id)) {
                railways.removeGraphAndGroup(level.getServer(), graph);
                railways.sync.graphRemoved(graph);
            }
        }
    }

    private static void registerTracks(final ServerLevel level, final List<BlockPos> positions) {
        if (positions.isEmpty()) {
            return;
        }
        final Set<BlockPos> seeds = new LinkedHashSet<>(positions);
        final Set<BlockPos> visited = new HashSet<>();
        for (final BlockPos seed : seeds) {
            if (visited.contains(seed)) {
                continue;
            }
            final BlockState state = level.getBlockState(seed);
            if (!(state.getBlock() instanceof ITrackBlock track)) {
                visited.add(seed);
                continue;
            }
            if (isRegistered(level, seed, state, track)) {
                visited.add(seed);
                continue;
            }
            TrackPropagator.onRailAdded(level, seed, state);
            // One onRailAdded call rebuilds the whole connected component; mark its track blocks so the other
            // moved blocks of the same component do not rebuild it again.
            final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(seed);
            visited.add(seed);
            while (!queue.isEmpty()) {
                final BlockPos pos = queue.poll();
                final BlockState current = level.getBlockState(pos);
                if (!(current.getBlock() instanceof ITrackBlock currentTrack)) {
                    continue;
                }
                for (final DiscoveredLocation end : currentTrack.getConnected(level, pos, current, false, null)) {
                    for (final BlockPos adjacent : end.allAdjacent()) {
                        if (!visited.add(adjacent)) {
                            continue;
                        }
                        if (level.getBlockState(adjacent).getBlock() instanceof ITrackBlock) {
                            queue.add(adjacent);
                        }
                    }
                }
            }
        }
    }

    private static boolean isRegistered(final ServerLevel level, final BlockPos pos, final BlockState state,
                                        final ITrackBlock track) {
        final var axes = track.getTrackAxes(level, pos, state);
        if (axes.isEmpty()) {
            return false;
        }
        final Vec3 axis = axes.getFirst();
        return TrackGraphHelper.getGraphLocationAt(level, pos, AxisDirection.POSITIVE, axis) != null
                || TrackGraphHelper.getGraphLocationAt(level, pos, AxisDirection.NEGATIVE, axis) != null;
    }

    private static void pruneStaleNodes(final ServerLevel level, final int minX, final int minY, final int minZ,
                                        final int maxX, final int maxY, final int maxZ,
                                        final boolean loadedChunksOnly) {
        final GlobalRailwayManager railways = Create.RAILWAYS;
        if (railways.trackNetworks == null) {
            return;
        }
        for (final TrackGraph graph : new ArrayList<>(railways.trackNetworks.values())) {
            final List<TrackNodeLocation> stale = new ArrayList<>();
            for (final TrackNodeLocation location : new ArrayList<>(graph.getNodes())) {
                if (!level.dimension().equals(location.getDimension())) {
                    continue;
                }
                final Vec3 pos = location.getLocation();
                final int x = (int) Math.floor(pos.x);
                final int y = (int) Math.floor(pos.y);
                final int z = (int) Math.floor(pos.z);
                if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) {
                    continue;
                }
                final BlockPos blockPos = BlockPos.containing(pos);
                if (loadedChunksOnly && !level.hasChunkAt(blockPos)) {
                    continue;
                }
                if (!hasTrackNear(level, blockPos, 2, loadedChunksOnly)) {
                    stale.add(location);
                }
            }
            for (final TrackNodeLocation location : stale) {
                final TrackNode node = graph.locateNode(location);
                if (node == null) {
                    continue;
                }
                if (graph.removeNode(level, location)) {
                    railways.sync.nodeRemoved(graph, node);
                }
            }
            if (graph.isEmpty() && railways.trackNetworks.containsKey(graph.id)) {
                railways.removeGraphAndGroup(level.getServer(), graph);
                railways.sync.graphRemoved(graph);
            }
        }
    }

    private static boolean hasTrackNear(final ServerLevel level, final BlockPos center, final int radius,
                                        final boolean loadedChunksOnly) {
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            if (loadedChunksOnly && !level.hasChunkAt(pos)) {
                // Neighbouring chunk not loaded: do not treat the unknown blocks as air.
                return true;
            }
            if (level.getBlockState(pos).getBlock() instanceof ITrackBlock) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEmpty(final BoundingBox3ic bounds) {
        return bounds == null || bounds == BoundingBox3i.EMPTY
                || bounds.minX() > bounds.maxX() || bounds.minY() > bounds.maxY() || bounds.minZ() > bounds.maxZ();
    }

    private static boolean contains(final BoundingBox3ic bounds, final Vec3 pos) {
        return pos.x >= bounds.minX() - 0.5 && pos.x <= bounds.maxX() + 1.5
                && pos.y >= bounds.minY() - 0.5 && pos.y <= bounds.maxY() + 1.5
                && pos.z >= bounds.minZ() - 0.5 && pos.z <= bounds.maxZ() + 1.5;
    }
}
