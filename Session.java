package dev.quillrivers;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** One player's current drawing, settings and undo history. */
public class Session {
    record Snapshot(ResourceKey<Level> dimension, Map<BlockPos, BlockState> blocks) {}

    final List<BlockPos> points = new ArrayList<>();
    final Deque<Snapshot> undo = new ArrayDeque<>();
    ResourceKey<Level> dimension;
    Style style = Style.MEADOW;
    boolean lake = false;
    boolean plants = true;
    boolean clearTrees = true;
    int width = 7;
    int depth = 3;
    long seed = 1;

    static Map<BlockPos, BlockState> newChanges() {
        return new LinkedHashMap<>();
    }
}
