package com.boxsmp.api.box;

public final class BoxDimensions {

    public static final int BASE_SIDE = 4;

    public static final int STEP = 2;

    public static final int MAX_LEVEL = 100;

    private BoxDimensions() {
    }

    public static int sideForLevel(int level) {
        int effective = Math.min(Math.max(level, 1), MAX_LEVEL);
        return BASE_SIDE + STEP * (effective - 1);
    }

    public static long blocksForLevel(int level) {
        long side = sideForLevel(level);
        return side * side;
    }

    public static boolean canGrow(int level) {
        return level < MAX_LEVEL;
    }
}
