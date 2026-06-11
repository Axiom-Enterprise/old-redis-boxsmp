package com.boxsmp.api.box;

public final class BoxDimensions {

    public static final int BASE_SIDE = 4;

    public static final int STEP = 2;

    public static final int MAX_LEVEL = 100;

    private BoxDimensions() {
    }

    public static int sideForLevel(int level) {
        return sideForLevel(level, BASE_SIDE, STEP, MAX_LEVEL);
    }

    /** Side length (blocks) for a level using server-configured scaling. */
    public static int sideForLevel(int level, int baseSide, int step, int maxLevel) {
        int effective = Math.min(Math.max(level, 1), maxLevel);
        return baseSide + step * (effective - 1);
    }

    public static long blocksForLevel(int level) {
        long side = sideForLevel(level);
        return side * side;
    }

    /** Number of 16-block chunks a side of {@code side} blocks spans (rounded up). */
    public static int chunksForSide(int side) {
        return (side + 15) / 16;
    }

    public static boolean canGrow(int level) {
        return level < MAX_LEVEL;
    }
}
