package dev.quillrivers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Turns a drawing into blocks, and undoes it. */
final class Builder {
    private static final int MAX_COLUMNS = 60_000;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    /** One column of water: surface height and how deep it is. */
    private record Column(int surface, int depth) {}

    private record Cell(int x, int z) {}

    private final ServerLevel level;
    private final Session s;
    private final Random random;
    private final Map<BlockPos, BlockState> changes = Session.newChanges();

    private Builder(ServerLevel level, Session s) {
        this.level = level;
        this.s = s;
        this.random = new Random(s.seed);
    }

    /** Returns a message for the player. */
    static String build(ServerLevel level, Session s) {
        if (s.points.isEmpty()) return "Right-click the ground to add points first.";
        if (!s.lake && s.points.size() < 2) return "A river needs at least 2 points.";
        if (s.lake && s.points.size() == 2) return "A lake needs 1 point, or 3 or more.";

        // Refuse unloaded areas rather than building half a river.
        int pad = s.width * 2 + 4;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : s.points) {
            minX = Math.min(minX, p.getX() - pad);
            maxX = Math.max(maxX, p.getX() + pad);
            minZ = Math.min(minZ, p.getZ() - pad);
            maxZ = Math.max(maxZ, p.getZ() + pad);
        }
        if ((long) (maxX - minX) * (maxZ - minZ) > 250_000L) return "That drawing is too big. Build it in sections.";
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) return "Part of the drawing isn't loaded. Move closer or draw a smaller section.";
            }
        }

        Builder b = new Builder(level, s);
        Map<Cell, Column> water = s.lake ? b.planLake() : b.planRiver();
        if (water.size() > MAX_COLUMNS) return "That's too much water. Use fewer points or a smaller width.";
        b.place(water);
        s.undo.push(new Session.Snapshot(level.dimension(), b.changes));
        while (s.undo.size() > 5) s.undo.removeLast();
        return "Built " + (s.lake ? "lake" : "river") + ". Use /quill undo to remove it.";
    }

    private Map<Cell, Column> planRiver() {
        List<Shape.Point> line = Shape.curve(s.points);
        Map<Cell, Column> water = new LinkedHashMap<>();
        Map<Cell, Double> nearest = new HashMap<>();
        int surface = Integer.MAX_VALUE;
        double phase = random.nextDouble() * 10;

        for (int i = 0; i < line.size(); i++) {
            Shape.Point p = line.get(i);
            Shape.Point next = line.get(Math.min(i + 1, line.size() - 1));
            Shape.Point prev = line.get(Math.max(i - 1, 0));
            double dx = next.x() - prev.x(), dz = next.z() - prev.z();
            double len = Math.max(0.001, Math.hypot(dx, dz));
            double half = s.width / 2.0 + Math.sin(i * 0.09 + phase) * s.width * 0.1;

            // Water only ever goes downhill along the drawing direction.
            int ground = ground((int) Math.floor(p.x()), (int) Math.floor(p.z()));
            for (int side = -1; side <= 1; side += 2) {
                ground = Math.min(ground, ground(
                        (int) Math.floor(p.x() - dz / len * half * side),
                        (int) Math.floor(p.z() + dx / len * half * side)));
            }
            surface = Math.min(surface, ground);

            int r = (int) Math.ceil(half);
            for (int x = (int) Math.floor(p.x()) - r; x <= Math.floor(p.x()) + r; x++) {
                for (int z = (int) Math.floor(p.z()) - r; z <= Math.floor(p.z()) + r; z++) {
                    double ratio = Math.hypot(x + 0.5 - p.x(), z + 0.5 - p.z()) / half;
                    Cell cell = new Cell(x, z);
                    if (ratio > 1 || ratio >= nearest.getOrDefault(cell, 2.0)) continue;
                    nearest.put(cell, ratio);
                    int depth = Math.max(1, (int) Math.round(s.depth * (1 - ratio * ratio)));
                    water.put(cell, new Column(surface, depth));
                }
            }
        }
        return water;
    }

    private Map<Cell, Column> planLake() {
        Map<Cell, Column> water = new LinkedHashMap<>();
        boolean round = s.points.size() == 1;
        BlockPos c = s.points.get(0);
        double radius = s.width * 1.5;
        double p1 = random.nextDouble() * 6, p2 = random.nextDouble() * 6;

        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int surface = Integer.MAX_VALUE;
        for (BlockPos p : s.points) {
            int pad = round ? (int) (radius * 1.3) + 1 : 0;
            minX = Math.min(minX, p.getX() - pad);
            maxX = Math.max(maxX, p.getX() + pad);
            minZ = Math.min(minZ, p.getZ() - pad);
            maxZ = Math.max(maxZ, p.getZ() + pad);
            surface = Math.min(surface, ground(p.getX(), p.getZ()));
        }
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                double fromShore;
                if (round) {
                    double dx = x - c.getX(), dz = z - c.getZ();
                    double angle = Math.atan2(dz, dx);
                    double edge = radius * (1 + 0.15 * Math.sin(angle * 3 + p1) + 0.08 * Math.sin(angle * 5 + p2));
                    fromShore = edge - Math.hypot(dx, dz);
                    if (fromShore < 0) continue;
                } else {
                    if (!Shape.inside(s.points, x + 0.5, z + 0.5)) continue;
                    fromShore = Shape.edgeDistance(s.points, x + 0.5, z + 0.5);
                }
                int depth = Math.max(1, Math.min(s.depth, 1 + (int) (fromShore / 2)));
                water.put(new Cell(x, z), new Column(surface, depth));
            }
        }
        return water;
    }

    private void place(Map<Cell, Column> water) {
        List<BlockPos> falls = new ArrayList<>();
        Block[] bed = s.style.bed;

        for (Map.Entry<Cell, Column> e : water.entrySet()) {
            int x = e.getKey().x(), z = e.getKey().z();
            int top = e.getValue().surface();
            int floor = top - e.getValue().depth();
            if (floor - 1 <= level.getMinY()) continue;

            clearAbove(x, z, top);
            // Riverbed in small patches, plus support underneath if there's a gap.
            Block patch = bed[Math.floorMod((x / 3) * 31 + (z / 3) * 17 + (int) s.seed, bed.length)];
            set(new BlockPos(x, floor, z), patch.defaultBlockState());
            BlockPos under = new BlockPos(x, floor - 1, z);
            if (level.getBlockState(under).canBeReplaced()) set(under, Blocks.STONE.defaultBlockState());
            for (int y = floor + 1; y <= top; y++) {
                set(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState());
            }
            if (e.getValue().depth() >= 3 && random.nextInt(60) == 0) {
                set(new BlockPos(x, floor + 1, z), s.style.rock.defaultBlockState());
            }
        }

        // Banks: close any side gap, then decorate the shore.
        for (Map.Entry<Cell, Column> e : water.entrySet()) {
            int top = e.getValue().surface();
            for (Direction d : SIDES) {
                int x = e.getKey().x() + d.getStepX(), z = e.getKey().z() + d.getStepZ();
                Column other = water.get(new Cell(x, z));
                if (other != null) {
                    if (other.surface() < top) falls.add(new BlockPos(e.getKey().x(), top, e.getKey().z()));
                    continue;
                }
                for (int y = top - e.getValue().depth(); y <= top; y++) {
                    BlockPos side = new BlockPos(x, y, z);
                    BlockState there = level.getBlockState(side);
                    if (there.canBeReplaced() || there.is(BlockTags.LEAVES)) {
                        set(side, (y == top ? s.style.bank : Blocks.STONE).defaultBlockState());
                    }
                }
                decorate(x, z, top);
            }
        }

        // Let water spill over steps so waterfalls flow.
        for (BlockPos pos : falls) level.scheduleTick(pos, Fluids.WATER, 5);
    }

    private void decorate(int x, int z, int top) {
        if (!s.plants) return;
        BlockPos shore = new BlockPos(x, top, z);
        BlockPos above = shore.above();
        if (!level.getBlockState(above).isAir() || level.getBlockState(shore).hasBlockEntity()) return;
        set(shore, s.style.bank.defaultBlockState());
        int roll = random.nextInt(100);
        if (roll < 4) {
            set(above, s.style.rock.defaultBlockState());
        } else if (roll < 25) {
            BlockState plant = s.style.plant.defaultBlockState();
            if (!plant.isAir() && plant.canSurvive(level, above)) set(above, plant);
        }
    }

    /** Digs out everything above the water so hills become a channel. */
    private void clearAbove(int x, int z, int top) {
        int highest = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), top + 48);
        for (int y = top + 1; y <= highest; y++) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (!s.clearTrees && (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES))) continue;
            set(pos, Blocks.AIR.defaultBlockState());
        }
    }

    /** Height of the top ground block, ignoring trees and plants. */
    private int ground(int x, int z) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        while (y > level.getMinY()) {
            BlockState state = level.getBlockState(new BlockPos(x, y, z));
            boolean soft = state.isAir() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                    || (state.canBeReplaced() && state.getFluidState().isEmpty());
            if (!soft) break;
            y--;
        }
        return y;
    }

    /** Changes a block and remembers what was there. Never touches chests or other containers. */
    private void set(BlockPos pos, BlockState state) {
        BlockState old = level.getBlockState(pos);
        if (old == state || old.hasBlockEntity() || old.is(Blocks.BEDROCK)) return;
        changes.putIfAbsent(pos, old);
        level.setBlock(pos, state, FLAGS);
    }

    static void restore(ServerLevel level, Session.Snapshot snapshot) {
        List<Map.Entry<BlockPos, BlockState>> list = new ArrayList<>(snapshot.blocks().entrySet());
        for (int i = list.size() - 1; i >= 0; i--) {
            level.setBlock(list.get(i).getKey(), list.get(i).getValue(), FLAGS);
        }
        // Wake neighbouring water so spilled flow drains away.
        for (Map.Entry<BlockPos, BlockState> e : list) {
            for (Direction d : Direction.values()) {
                BlockPos n = e.getKey().relative(d);
                var fluid = level.getFluidState(n);
                if (!fluid.isEmpty()) level.scheduleTick(n, fluid.getType(), 5);
            }
        }
    }
}
