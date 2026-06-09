package com.boxsmp.api.geometry;

public record Region(String world, int minX, int minZ, int maxX, int maxZ) {

    public static Region square(String world, int centerX, int centerZ, int side) {
        int half = side / 2;

        int minX = centerX - half;
        int minZ = centerZ - half;
        int maxX = centerX + (side - half) - 1;
        int maxZ = centerZ + (side - half) - 1;
        return new Region(world, minX, minZ, maxX, maxZ);
    }

    public boolean contains(String world, int x, int z) {
        return this.world.equals(world) && x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public int distanceTo(int x, int z) {
        int dx = Math.max(Math.max(minX - x, x - maxX), 0);
        int dz = Math.max(Math.max(minZ - z, z - maxZ), 0);
        return Math.max(dx, dz);
    }

    public int sideX() {
        return maxX - minX + 1;
    }

    public int sideZ() {
        return maxZ - minZ + 1;
    }
}
