package net.uozzi.mixcpipes;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.PipeConnection;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.createmod.catnip.data.Iterate;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.uozzi.mixcpipes.MIxCreatePipesAutoExtractFluidsCompat;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = MIxCreatePipesAutoExtractFluidsCompat.MODID)
public final class VirtualPump {
    private static final float PRESSURE = 64;
    private static final int INTERVAL = 20;
    private static final Map<Level, Map<BlockFace, Source>> SOURCES = new WeakHashMap<>();

    private VirtualPump() {
    }

    public static void tryPressurize(Level level, BlockPos pipePos, Direction pipeSide) {
        if (level.isClientSide) return;
        FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, pipePos);
        if (pipe == null) return;
        PipeConnection connection = pipe.getConnection(pipeSide);
        if (connection == null) return;

        long now = level.getGameTime();
        BlockFace start = new BlockFace(pipePos.relative(pipeSide), pipeSide.getOpposite());
        Source source = SOURCES.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(start, f -> new Source());
        source.seen = now;
        if (now - source.checked < INTERVAL) return;
        source.checked = now;

        if (connection.getPressure().getFirst() <= 0) distribute(level, start);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        Level level = event.getLevel();
        if (level.isClientSide || level.getGameTime() % INTERVAL != 0) return;
        Map<BlockFace, Source> sources = SOURCES.get(level);
        if (sources == null) return;

        long now = level.getGameTime();
        sources.entrySet().removeIf(entry -> {
            if (now - entry.getValue().seen <= INTERVAL * 2) return false;
            release(level, entry.getKey().getConnectedPos());
            return true;
        });
    }

    private static void release(Level level, BlockPos pipePos) {
        if (level.isLoaded(pipePos) && FluidPropagator.getPipe(level, pipePos) != null)
            FluidPropagator.propagateChangedPipe(level, pipePos, level.getBlockState(pipePos));
    }

    private static void distribute(Level level, BlockFace start) {
        BlockPos origin = start.getPos();
        BlockPos first = start.getConnectedPos();
        Map<BlockPos, Node> graph = new HashMap<>();
        Set<BlockFace> targets = new HashSet<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
        int range = FluidPropagator.getPumpRange();

        node(graph, origin, 0).faces().put(start.getFace(), false);
        node(graph, first, 1).faces().put(start.getOppositeFace(), true);
        frontier.add(first);

        while (!frontier.isEmpty()) {
            BlockPos pos = frontier.poll();
            if (!level.isLoaded(pos) || !visited.add(pos)) continue;
            FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, pos);
            if (pipe == null) continue;
            Node current = graph.get(pos);

            for (Direction dir : FluidPropagator.getPipeConnections(level.getBlockState(pos), pipe)) {
                BlockFace face = new BlockFace(pos, dir);
                BlockPos next = face.getConnectedPos();
                if (!level.isLoaded(next) || face.isEquivalent(start)) continue;

                if (isEndpoint(level, face)) {
                    current.faces().put(dir, false);
                    targets.add(face);
                    continue;
                }

                FluidTransportBehaviour nextPipe = FluidPropagator.getPipe(level, next);
                if (nextPipe == null || nextPipe.blockEntity instanceof PumpBlockEntity || visited.contains(next)) continue;

                current.faces().put(dir, false);
                if (current.distance() + 1 >= range) {
                    targets.add(face);
                    continue;
                }
                node(graph, next, current.distance() + 1).faces().put(dir.getOpposite(), true);
                frontier.add(next);
            }
        }

        Map<Integer, Set<BlockFace>> valid = new HashMap<>();
        search(graph, targets, valid, new BlockFace(origin, start.getOppositeFace()));

        for (Set<BlockFace> faces : valid.values()) {
            float pressure = PRESSURE / Math.max(1, faces.size() - 1);
            for (BlockFace face : faces) {
                if (face.getPos().equals(origin)) continue;
                FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, face.getPos());
                if (pipe != null)
                    pipe.addPressure(face.getFace(), graph.get(face.getPos()).faces().get(face.getFace()), pressure);
            }
        }
    }

    private static boolean search(Map<BlockPos, Node> graph, Set<BlockFace> targets,
                                  Map<Integer, Set<BlockFace>> valid, BlockFace current) {
        Node node = graph.get(current.getPos());
        if (node == null) return false;

        boolean found = false;
        for (Direction dir : Iterate.directions) {
            Boolean inbound = node.faces().get(dir);
            if (dir == current.getFace() || inbound == null) continue;

            BlockFace face = new BlockFace(current.getPos(), dir);
            if (targets.contains(face)
                    || !inbound && search(graph, targets, valid, new BlockFace(face.getConnectedPos(), dir.getOpposite()))) {
                valid.computeIfAbsent(node.distance(), d -> new HashSet<>()).add(face);
                found = true;
            }
        }
        if (found) valid.computeIfAbsent(node.distance(), d -> new HashSet<>()).add(current);
        return found;
    }

    private static boolean isEndpoint(Level level, BlockFace face) {
        BlockPos pos = face.getConnectedPos();
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);

        if (PumpBlock.isPump(state) && be instanceof PumpBlockEntity) {
            Direction facing = state.getValue(PumpBlock.FACING);
            if (facing.getAxis() == face.getFace().getAxis()) return facing != face.getOppositeFace();
        }

        FluidTransportBehaviour pipe = FluidPropagator.getPipe(level, pos);
        if (pipe != null && pipe.canHaveFlowToward(state, face.getOppositeFace())) return false;
        if (be != null && level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face.getOppositeFace()) != null) return true;
        return FluidPropagator.isOpenEnd(level, face.getPos(), face.getFace());
    }

    private static Node node(Map<BlockPos, Node> graph, BlockPos pos, int distance) {
        return graph.computeIfAbsent(pos, p -> new Node(distance, new EnumMap<>(Direction.class)));
    }

    private record Node(int distance, Map<Direction, Boolean> faces) {
    }

    private static final class Source {
        long seen;
        long checked = -INTERVAL;
    }
}