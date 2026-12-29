package dev.quillrivers;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The look of a river: riverbed mix, bank block, bank decoration and rock type. */
public enum Style {
    MEADOW(Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.MOSSY_COBBLESTONE, Blocks.SAND, Blocks.GRAVEL, Blocks.CLAY),
    FOREST(Blocks.MOSS_BLOCK, Blocks.FERN, Blocks.MOSSY_COBBLESTONE, Blocks.DIRT, Blocks.GRAVEL, Blocks.MUD),
    DESERT(Blocks.SAND, Blocks.DEAD_BUSH, Blocks.SANDSTONE, Blocks.SAND, Blocks.SAND, Blocks.SANDSTONE),
    SNOWY(Blocks.SNOW_BLOCK, Blocks.AIR, Blocks.PACKED_ICE, Blocks.GRAVEL, Blocks.STONE, Blocks.GRAVEL),
    VOLCANO(Blocks.BLACKSTONE, Blocks.AIR, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.MAGMA_BLOCK);

    final Block bank;
    final Block plant;
    final Block rock;
    final Block[] bed;

    Style(Block bank, Block plant, Block rock, Block... bed) {
        this.bank = bank;
        this.plant = plant;
        this.rock = rock;
        this.bed = bed;
    }
}
