package com.boxsmp.plugin.box;

public final class GridSpace {

    private final int originX;
    private final int originZ;
    private final int spacing;

    public GridSpace(int originX, int originZ, int spacing) {
        this.originX = originX;
        this.originZ = originZ;
        this.spacing = spacing;
    }

    public int centerX(int gridX) {
        return originX + gridX * spacing;
    }

    public int centerZ(int gridZ) {
        return originZ + gridZ * spacing;
    }

    public int cellX(int worldX) {
        return Math.floorDiv(worldX - originX + spacing / 2, spacing);
    }

    public int cellZ(int worldZ) {
        return Math.floorDiv(worldZ - originZ + spacing / 2, spacing);
    }

    public int spacing() {
        return spacing;
    }

    public static long key(int gridX, int gridZ) {
        return (((long) gridX) << 32) ^ (gridZ & 0xffffffffL);
    }
}
