package lucid.entities;

import lucid.algorithms.MidpointDisplacement;

/**
 * One mountain silhouette: a height (in rows above the horizon) for every
 * sample produced by midpoint displacement, plus the facts about how it was
 * generated so the recursion inspector can show them.
 */
public final class MountainRange {
    public final String name;
    /** {@code segments + 1} heights; sample i sits at screen column i. */
    public final double[] heights;
    public final int color;
    /** How strongly the base dissolves into haze, 0..1. */
    public final double haze;
    public final double roughness;
    /** Initial displacement in rows (after scaling to the final height range). */
    public final double displacement;
    public final long recursiveCalls;
    public final int maxDepth;

    public MountainRange(String name, double[] heights, int color, double haze, double roughness,
                         double displacement, long recursiveCalls, int maxDepth) {
        this.name = name;
        this.heights = heights;
        this.color = color;
        this.haze = haze;
        this.roughness = roughness;
        this.displacement = displacement;
        this.recursiveCalls = recursiveCalls;
        this.maxDepth = maxDepth;
    }

    public int segments() {
        return heights.length - 1;
    }

    public double heightAt(int column) {
        return heights[Math.max(0, Math.min(heights.length - 1, column))];
    }

    /** Height at a column as it was after {@code depth} levels of recursion. */
    public double heightAtDepth(int depth, int column) {
        return MidpointDisplacement.approximate(heights, depth, column);
    }

    /** Column of the highest visible peak within the first {@code width} columns. */
    public int peakColumn(int width) {
        int best = 0;
        for (int x = 1; x < Math.min(width, heights.length); x++) {
            if (heights[x] > heights[best]) {
                best = x;
            }
        }
        return best;
    }
}
