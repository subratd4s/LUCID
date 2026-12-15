package lucid.world.forest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import lucid.algorithms.FloodFill;
import lucid.algorithms.GridBfs;
import lucid.algorithms.GridDfs;
import lucid.algorithms.RecursiveTree;
import lucid.events.EventScheduler;
import lucid.events.WorldEvent;
import lucid.math.MathUtil;
import lucid.math.Noise;
import lucid.particles.Particle;
import lucid.particles.ParticleSystem;
import lucid.particles.ParticleType;
import lucid.physics.Atmosphere;
import lucid.rendering.Compositor;
import lucid.rendering.FrameBuffer;
import lucid.rendering.Glyphs;
import lucid.structures.BranchNode;
import lucid.structures.NavGrid;
import lucid.structures.ParticleList;
import lucid.structures.SpatialHash;
import lucid.util.Rng;
import lucid.world.DreamWorld;
import lucid.world.Gate;
import lucid.world.Quality;

/**
 * Dream II - The Silent Forest.
 *
 * An old bioluminescent wood at midnight. The upper part of the picture is
 * the forest seen from the side; the lower part is the forest floor seen
 * obliquely, and that floor IS the navigation grid: one grid cell per screen
 * cell, rows {@link #floorTop}..height-1.
 *
 * This class is the simulation. It generates the forest from a seed and
 * advances it in fixed steps; {@link SilentForestPainter} draws it.
 *
 * Structures and algorithms at work here:
 *   recursion + tree      every tree is grown by {@link RecursiveTree} into {@code BranchNode}s
 *   2D arrays             the {@link NavGrid} of the floor
 *   flood fill            {@link FloodFill} finds the connected bodies of water
 *   stack + DFS           {@link GridDfs} labels walkable regions and drives exploring creatures
 *   queue + BFS           {@link GridBfs} finds the creatures' shortest paths
 *   linked list           fireflies live in the shared {@link ParticleSystem}
 *   spatial hash          {@link SpatialHash} keeps fireflies from clumping
 *   priority queue        {@link EventScheduler} decides what the forest does next
 *
 * Generation is deterministic: each subsystem draws from its own random
 * stream forked from the seed, always in the same order.
 */
public final class SilentForest implements DreamWorld {
    public static final String ID = "silent-forest";
    /** A terminal cell is about twice as tall as wide; distances are measured in "square units" (row x 2). */
    public static final double ASPECT = 2.0;

    /** Radius within which two fireflies push each other apart, in square units. */
    public static final double SEPARATION = 2.6;
    /** Side of one spatial-hash cell, in square units. */
    public static final double HASH_CELL = 4.0;
    /** Speed at which a bioluminescent pulse spreads over the floor, square units per second. */
    public static final double PULSE_SPEED = 13.0;
    public static final double PULSE_WIDTH = 3.2;

    /** A connected body of water found by flood fill, with what the forest concluded about it. */
    public static final class WaterBody {
        public final FloodFill.Region region;
        /** True if the region touches both the back and the front edge of the floor: it flows. */
        public final boolean river;
        /** A walkable cell on the shore, or -1. */
        public int shoreCell = -1;

        WaterBody(FloodFill.Region region, boolean river) {
            this.region = region;
            this.river = river;
        }

        public String kind() {
            return river ? "river" : "pond";
        }
    }

    /** A place where the river can be crossed. */
    public static final class Ford {
        public final int row;
        public final int colFrom;
        public final int colTo;
        /** True for a fallen log, false for stepping stones. */
        public final boolean log;

        Ford(int row, int colFrom, int colTo, boolean log) {
            this.row = row;
            this.colFrom = colFrom;
            this.colTo = colTo;
            this.log = log;
        }
    }

    /** One glowing mushroom. */
    public static final class Mushroom {
        public final int col;
        public final int row;
        /** 0 small, 1 medium, 2 tall. */
        public final int size;
        public final double phase;

        Mushroom(int col, int row, int size, double phase) {
            this.col = col;
            this.row = row;
            this.size = size;
            this.phase = phase;
        }
    }

    /** A ring of mushrooms around one centre cell. */
    public static final class MushroomCluster {
        public final int col;
        public final int row;
        public final List<Mushroom> caps = new ArrayList<>();
        /** Simulation time at which a pulse last reached (or left) this cluster. */
        public double flareTime = -1e9;

        MushroomCluster(int col, int row) {
            this.col = col;
            this.row = row;
        }
    }

    /** A boulder on the floor. */
    public static final class Rock {
        public final int col;
        public final int row;
        public final int width;

        Rock(int col, int row, int width) {
            this.col = col;
            this.row = row;
            this.width = width;
        }
    }

    /** Something a creature may decide to walk to. */
    public static final class Poi {
        public static final int MUSHROOMS = 0;
        public static final int POND = 1;
        public static final int GATE = 2;

        public final int kind;
        /** The walkable cell a creature stands on when it has arrived. */
        public final int cell;
        /** Index into the list for that kind (cluster, water body or gate). */
        public final int index;

        Poi(int kind, int cell, int index) {
            this.kind = kind;
            this.cell = cell;
            this.index = index;
        }

        public String name() {
            return kind == MUSHROOMS ? "mushroom ring" : (kind == POND ? "pond" : "gate");
        }
    }

    /** A point fireflies like to gather around. Position in screen cells, radius in square units. */
    public static final class Attractor {
        public final double x;
        public final double y;
        public final double radius;
        public final double weight;
        public final boolean cool;

        Attractor(double x, double y, double radius, double weight, boolean cool) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.weight = weight;
            this.cool = cool;
        }
    }

    /** One of the two portals, as it stands on the forest floor. */
    public static final class GateSite {
        public final Gate gate;
        /** Grid cell of the opening. */
        public final int col;
        public final int row;
        public final int halfWidth;
        public final int tall;
        /** True for the hollow gate (a ring), false for the moon gate (an arch). */
        public final boolean ring;
        public int approachCell = -1;
        public double energy = 0.2;
        public double activeUntil = -1;

        GateSite(Gate gate, int col, int row, int halfWidth, int tall, boolean ring) {
            this.gate = gate;
            this.col = col;
            this.row = row;
            this.halfWidth = halfWidth;
            this.tall = tall;
            this.ring = ring;
        }
    }

    private final long seed;
    private final Quality quality;
    public final int width;
    public final int height;
    /** First screen row of the forest floor; grid row r is screen row floorTop + r. */
    public final int floorTop;
    public final int floorRows;
    public final Noise noise;

    // Terrain
    public final NavGrid grid;
    /** Height of the ground at each cell; cells below zero are under water. */
    public final double[][] elevation;
    public final double[] riverCentre;
    public final double[] riverHalf;
    public final List<Ford> fords = new ArrayList<>();
    public final List<Rock> rocks = new ArrayList<>();
    /** The flood fill that labelled the water when the dream was generated. */
    public final FloodFill waterFill;
    public final List<WaterBody> waters = new ArrayList<>();
    /** Sizes of the connected walkable regions found by depth-first search. */
    public final List<Integer> regionSizes = new ArrayList<>();
    public int mainRegion = -1;
    /** Every cell of the main walkable region. */
    public int[] mainCells = new int[0];
    public final long regionDfsPushes;

    // Trees
    public final boolean heroLeft;
    public final List<ForestTree> farTrees = new ArrayList<>();
    /** Trees that stand on the grid (middle layer and the hero), sorted from back to front. */
    public final List<ForestTree> standing = new ArrayList<>();
    public final List<ForestTree> nearTrees = new ArrayList<>();
    public ForestTree hero;
    public int selectedTree;
    private int branchNodes;
    private int treeCalls;
    private int deepestBranch;

    // Things on the floor
    public final List<MushroomCluster> clusters = new ArrayList<>();
    public final List<Poi> pois = new ArrayList<>();
    public final List<GateSite> gateSites = new ArrayList<>();
    private final List<Gate> gates = new ArrayList<>();
    public final GateSite moonGate;
    public final GateSite hollowGate;

    // Waypoint lattice for exploring creatures
    public final NavGrid lattice;
    /** latticeCell[i] = the grid cell that waypoint i stands on, or -1. */
    public final int[] latticeCell;
    public final int latticeStepCols;
    public final int latticeStepRows;

    // Life
    public final Creature[] creatures;
    public int selectedCreature;
    private final GridBfs hopBfs;
    private long pathSearches;
    private int lastSearchVisited;
    private int lastSearchSteps = -1;

    public final ParticleSystem particles;
    public final SpatialHash fireflyHash;
    public final List<Attractor> attractors = new ArrayList<>();
    public final int fireflyTarget;
    /** Positions of the fireflies in square units, in list order, as of the last step. */
    public final double[] flyX;
    public final double[] flyY;
    public int flyCount;
    public int selectedFly;
    private final int[] neighbourBuffer = new int[96];
    public long lastQueries;
    public long lastCandidates;
    public long lastSeparations;
    private int emergencePending;
    private int emergenceAt;
    private double emergenceTimer;

    // Weather and events
    public final EventScheduler events = new EventScheduler();
    public final Atmosphere atmosphere = new Atmosphere();
    private final Rng creatureRng;
    private final Rng fireflyRng;
    private final Rng eventRng;
    private final Deque<String> eventLog = new ArrayDeque<>();
    public double fogOffset;
    /** Cluster the current (or last) bioluminescent pulse started from, and when. */
    public int pulseOrigin;
    public double pulseStart = -1e9;
    public final double pulseReach;
    private int manualCounter;

    private double time;
    private long steps;

    private final SilentForestPainter painter = new SilentForestPainter();

    public SilentForest(long seed, int width, int height) {
        this(seed, width, height, Quality.BALANCED);
    }

    public SilentForest(long seed, int width, int height, Quality quality) {
        this.seed = seed;
        this.quality = quality;
        this.width = Math.max(40, width);
        this.height = Math.max(14, height);
        int w = this.width;
        int h = this.height;
        floorTop = (int) Math.round(h * 0.55);
        floorRows = h - floorTop;
        noise = new Noise(seed * 0x2545F4914F6CDD1DL + 177);
        grid = new NavGrid(w, floorRows);
        elevation = new double[floorRows][w];
        riverCentre = new double[floorRows];
        riverHalf = new double[floorRows];
        pulseReach = Math.sqrt((double) w * w + (floorRows * ASPECT) * (floorRows * ASPECT));
        atmosphere.wind = 0.5;
        atmosphere.windTarget = 0.5;
        atmosphere.fog = 0.45;
        atmosphere.fogTarget = 0.45;
        Rng root = new Rng(seed);

        // --- 1. Composition: the great tree off-centre, the river on the other side of it ---
        Rng layout = root.fork("forest-layout");
        heroLeft = layout.chance(0.5);
        int heroCol = (int) Math.round(w * (heroLeft ? layout.range(0.27, 0.33) : layout.range(0.67, 0.73)));
        int heroRow = MathUtil.clamp((int) Math.round(floorRows * layout.range(0.30, 0.40)), 1,
            Math.max(1, floorRows - 3));
        boolean[][] reserved = new boolean[floorRows][w];

        // --- 2. Terrain rules decide which cells are water ---
        generateTerrain(layout);
        placeFords(layout, reserved);

        // --- 3. The two gates ---
        boolean moonLeft = layout.chance(0.5);
        int gateRow = MathUtil.clamp((int) Math.round(floorRows * 0.30), 1, Math.max(1, floorRows - 3));
        int gateHalf = w >= 140 ? 2 : 1;
        int gateTall = h >= 36 ? 4 : 3;
        int leftCol = (int) Math.round(w * 0.11);
        int rightCol = (int) Math.round(w * 0.89);
        moonGate = new GateSite(new Gate("forgotten-sky", "moon gate", false),
            moonLeft ? leftCol : rightCol, gateRow, gateHalf, gateTall, false);
        hollowGate = new GateSite(new Gate("cosmic-void", "hollow gate", false),
            moonLeft ? rightCol : leftCol, gateRow, gateHalf, gateTall, true);
        gateSites.add(moonGate);
        gateSites.add(hollowGate);
        for (GateSite g : gateSites) {
            gates.add(g.gate);
            for (int c = g.col - g.halfWidth; c <= g.col + g.halfWidth; c++) {
                grid.set(c, g.row, NavGrid.GATE);
            }
            reserve(reserved, g.col - g.halfWidth - 3, g.col + g.halfWidth + 3, g.row - 1, g.row + 2);
        }
        syncGates();

        // --- 4. Trees, all grown by the same recursive generator ---
        Rng treeRng = root.fork("forest-trees");
        growHero(treeRng, heroCol, heroRow, reserved);
        growMiddleTrees(treeRng, reserved);
        growFarTrees(treeRng);
        growNearTrees(treeRng);
        standing.sort((a, b) -> a.gridRow != b.gridRow ? Integer.compare(a.gridRow, b.gridRow)
            : Double.compare(a.baseX, b.baseX));
        selectedTree = Math.max(0, standing.indexOf(hero));
        placeRocks(root.fork("forest-rocks"), reserved);

        // --- 5. Flood fill finds the connected bodies of water and measures them ---
        waterFill = new FloodFill(grid.water);
        waterFill.labelAll();
        for (int r = 0; r < floorRows; r++) {
            System.arraycopy(waterFill.label[r], 0, grid.waterRegion[r], 0, w);
        }
        for (FloodFill.Region region : waterFill.regions()) {
            waters.add(new WaterBody(region, region.minRow == 0 && region.maxRow == floorRows - 1));
        }

        // --- 6. Depth-first search labels the connected walkable regions ---
        regionDfsPushes = labelRegions();

        // --- 7. Mushrooms and the other places worth walking to ---
        placeMushrooms(root.fork("forest-mushrooms"), heroCol, heroRow);
        buildPointsOfInterest();

        // --- 8. The waypoint lattice exploring creatures follow ---
        hopBfs = new GridBfs(grid);
        latticeStepCols = Math.max(6, w / 20);
        latticeStepRows = Math.max(2, floorRows / 7);
        int lcols = (w + latticeStepCols - 1) / latticeStepCols;
        int lrows = (floorRows + latticeStepRows - 1) / latticeStepRows;
        lattice = new NavGrid(lcols, lrows);
        latticeCell = new int[lcols * lrows];
        buildLattice();

        // --- 9. Creatures ---
        creatureRng = root.fork("forest-creatures");
        int creatureCount = MathUtil.clamp((int) Math.round(w / 30.0 * quality.scale), 3, 7);
        creatures = new Creature[creatureCount];
        for (int i = 0; i < creatureCount; i++) {
            creatures[i] = spawnCreature(i);
        }

        // --- 10. Fireflies: start with a settled population ---
        int base = quality == Quality.LOW ? 90 : (quality == Quality.HIGH ? 320 : 180);
        fireflyTarget = MathUtil.clamp((int) Math.round(base * w / 120.0), 24, 900);
        int capacity = fireflyTarget + fireflyTarget / 3 + 56;
        particles = new ParticleSystem(capacity);
        fireflyHash = new SpatialHash(HASH_CELL, capacity);
        flyX = new double[capacity];
        flyY = new double[capacity];
        fireflyRng = root.fork("forest-fireflies");
        buildAttractors();
        for (int i = 0; i < fireflyTarget * 4 / 5; i++) {
            spawnFirefly(pickAttractor(), fireflyRng.range(0.05, 0.85), false);
        }
        indexFireflies();

        // --- 11. The first events; each schedules its own successor when it runs ---
        eventRng = root.fork("forest-events");
        events.schedule(ForestEvent.WIND_CHANGE, eventRng.range(5, 8), -eventRng.range(0.8, 2.2), true);
        events.schedule(ForestEvent.FIREFLY_EMERGENCE, eventRng.range(9, 13), randomAttractor(), true);
        events.schedule(ForestEvent.BIO_PULSE, eventRng.range(15, 20), randomCluster(), true);
        events.schedule(ForestEvent.FOG_SHIFT, eventRng.range(22, 27), eventRng.range(0.75, 0.95), true);
        events.schedule(ForestEvent.MIGRATION, eventRng.range(30, 36), 1, true);
        events.schedule(ForestEvent.GATE_STIR, eventRng.range(39, 45), gateMagnitude(0, eventRng.range(9, 14)), true);
        events.schedule(ForestEvent.LIGHT_CHANGE, eventRng.range(48, 55), eventRng.range(1.12, 1.28), true);
    }

    // -------------------------------------------------------------- generation

    /**
     * Terrain rules. The ground has a gentle noise relief; a river bed is
     * carved along a meandering centre line that runs from the back of the
     * floor to the front and widens toward the viewer; one or two low basins
     * are pressed in. A cell whose elevation ends up below zero is water.
     * Nothing here knows which water cells belong together - that is what
     * the flood fill finds out afterwards.
     */
    private void generateTerrain(Rng layout) {
        int w = width;
        int rows = floorRows;
        double side = heroLeft ? 1 : -1;
        double meander = layout.range(0, 100);
        for (int r = 0; r < rows; r++) {
            double t = rows == 1 ? 0 : (double) r / (rows - 1);
            double centre = w * (0.5 + side * (0.02 + 0.13 * t))
                + (noise.value1(r * 0.33 + meander) - 0.5) * 2 * w * 0.05;
            riverCentre[r] = MathUtil.clamp(centre, 5, w - 6);
            riverHalf[r] = MathUtil.lerp(1.0, Math.max(2.4, w * 0.045), Math.pow(t, 1.3));
        }
        // Basins: {centre col, centre row, radius in cols, radius in rows}
        List<double[]> basins = new ArrayList<>();
        basins.add(new double[] {w * (heroLeft ? 0.15 : 0.85) + w * layout.range(-0.015, 0.015),
            rows * layout.range(0.66, 0.76), Math.max(3.5, w * 0.055), Math.max(1.3, rows * 0.15)});
        if (w >= 100) {
            basins.add(new double[] {w * (heroLeft ? 0.79 : 0.21) + w * layout.range(-0.01, 0.01),
                rows * layout.range(0.50, 0.58), Math.max(3.0, w * 0.038), Math.max(1.1, rows * 0.10)});
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < w; c++) {
                double e = 0.30 + 0.25 * noise.fbm2(c * 0.11 + 3, r * 0.42 + 11, 2);
                double d = (c + 0.5 - riverCentre[r]) / riverHalf[r];
                e -= 1.2 * Math.exp(-1.2 * d * d);
                for (double[] b : basins) {
                    double qx = (c + 0.5 - b[0]) / b[2];
                    double qy = (r + 0.5 - b[1]) / b[3];
                    double q = qx * qx + qy * qy;
                    if (q < 1) {
                        e -= 1.3 * (1 - q);
                    }
                }
                elevation[r][c] = e;
            }
        }
        // The bed is continuous: where the centre line shifts sideways between two rows,
        // the cells it passes over are under water too.
        for (int r = 0; r + 1 < rows; r++) {
            int a = (int) Math.floor(riverCentre[r]);
            int b = (int) Math.floor(riverCentre[r + 1]);
            for (int c = Math.min(a, b); c <= Math.max(a, b); c++) {
                elevation[r][c] = Math.min(elevation[r][c], -0.2);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < w; c++) {
                if (elevation[r][c] < 0) {
                    grid.set(c, r, NavGrid.WATER);
                }
            }
        }
    }

    /**
     * Makes one or two rows of the river shallow enough to cross: a fallen
     * log toward the back and stepping stones toward the front. Without
     * them the river would cut the floor in two.
     */
    private void placeFords(Rng layout, boolean[][] reserved) {
        int rows = floorRows;
        int back = MathUtil.clamp((int) Math.round(rows * layout.range(0.20, 0.30)), 1, Math.max(1, rows - 2));
        int front = MathUtil.clamp((int) Math.round(rows * layout.range(0.66, 0.80)), 1, Math.max(1, rows - 2));
        addFord(back, true, reserved);
        if (rows >= 8 && front - back >= 3) {
            addFord(front, false, reserved);
        }
    }

    private void addFord(int row, boolean log, boolean[][] reserved) {
        int centre = MathUtil.clamp((int) Math.floor(riverCentre[row]), 0, width - 1);
        if (!grid.water[row][centre]) {
            return;
        }
        int from = centre;
        int to = centre;
        while (from - 1 >= 0 && grid.water[row][from - 1]) {
            from--;
        }
        while (to + 1 < width && grid.water[row][to + 1]) {
            to++;
        }
        for (int c = from; c <= to; c++) {
            grid.set(c, row, NavGrid.FORD);
        }
        fords.add(new Ford(row, from, to, log));
        reserve(reserved, from - 4, to + 4, row - 1, row + 1);
    }

    private void reserve(boolean[][] reserved, int colFrom, int colTo, int rowFrom, int rowTo) {
        for (int r = Math.max(0, rowFrom); r <= Math.min(floorRows - 1, rowTo); r++) {
            for (int c = Math.max(0, colFrom); c <= Math.min(width - 1, colTo); c++) {
                reserved[r][c] = true;
            }
        }
    }

    /** True if a trunk may stand on cells colFrom..colTo of a row: dry, unreserved, and not on a bank. */
    private boolean clearForTrunk(boolean[][] reserved, int colFrom, int colTo, int row) {
        if (row < 0 || row >= floorRows || colFrom < 1 || colTo > width - 2) {
            return false;
        }
        for (int c = colFrom - 2; c <= colTo + 2; c++) {
            if (c < 0 || c >= width) {
                continue;
            }
            if (grid.terrain[row][c] != NavGrid.GROUND) {
                return false;
            }
            if (c >= colFrom - 1 && c <= colTo + 1 && reserved[row][c]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Grows a tree of the given species whose rest pose is close to
     * {@code targetUnits} tall. The species is first grown at its natural
     * size to measure it, then regrown from the same random stream at the
     * scale that fits; only the final tree is kept and counted.
     */
    private RecursiveTree fitTree(RecursiveTree.Shape species, Rng stream, String label, double targetUnits,
                                  double thickness) {
        double factor = 1;
        RecursiveTree tree = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            RecursiveTree.Shape shape = species.scaled(factor);
            if (thickness > 0) {
                shape.trunkThickness = thickness;
            }
            tree = RecursiveTree.grow(shape, stream.fork(label));
            tree.pose(0, 0, 0, 0);
            double top = 0;
            for (int i = 0; i < tree.nodes.size(); i++) {
                top = Math.min(top, tree.nodes.get(i).y1 - tree.nodes.get(i).leaves * 0.8);
            }
            double measured = Math.max(1, -top);
            if (Math.abs(measured - targetUnits) < targetUnits * 0.06) {
                break;
            }
            factor = MathUtil.clamp(factor * targetUnits / measured, 0.2, 6);
        }
        return tree;
    }

    private void register(ForestTree t) {
        branchNodes += t.tree.nodeCount();
        treeCalls += t.tree.recursiveCalls;
        deepestBranch = Math.max(deepestBranch, t.tree.maxDepth);
    }

    private void blockTrunk(ForestTree t, int colFrom, int colTo) {
        t.footLeft = colFrom;
        t.footRight = colTo;
        for (int c = colFrom; c <= colTo; c++) {
            grid.set(c, t.gridRow, NavGrid.TREE);
        }
    }

    private void growHero(Rng treeRng, int col, int row, boolean[][] reserved) {
        double thickness = MathUtil.clamp(width * 0.042, 3.0, 8.0);
        double target = (floorTop + row - 0.6) * ASPECT;
        RecursiveTree tree = fitTree(RecursiveTree.Shape.ancient(), treeRng, "hero", target, thickness);
        hero = new ForestTree(tree, ForestTree.Layer.HERO, col + 0.5, (floorTop + row + 1) * ASPECT - 0.2, row, 1);
        int half = (int) Math.round(thickness / 2);
        // The trunk and one root cell on each side block the floor.
        blockTrunk(hero, Math.max(0, col - half - 1), Math.min(width - 1, col + half + 1));
        reserve(reserved, col - half - 5, col + half + 5, row - 1, row + 1);
        standing.add(hero);
        register(hero);
    }

    private void growMiddleTrees(Rng treeRng, boolean[][] reserved) {
        int slots = MathUtil.clamp(width / 15, 4, 14);
        int backRows = Math.max(1, (int) Math.round(floorRows * 0.5));
        for (int i = 0; i < slots; i++) {
            Rng r = treeRng.fork("mid" + i);
            RecursiveTree.Shape species = pickSpecies(r, 0.45, 0.17, 0.23);
            // Forest-grown trees carry their crowns high on long bare trunks.
            species.trunkLength *= species.leader ? r.range(1.2, 1.6) : r.range(1.6, 2.2);
            for (int attempt = 0; attempt < 6; attempt++) {
                int col = (int) ((i + r.range(0.15, 0.85)) * width / slots);
                int row = r.nextInt(backRows);
                double t = backRows <= 1 ? 0 : (double) row / (backRows - 1);
                double rowsTall = MathUtil.lerp(floorTop * 0.62, floorTop * 0.92, t) * r.range(0.85, 1.12);
                if (Math.abs(col - (hero.baseX)) < width * 0.15) {
                    continue; // leave the hero's silhouette alone
                }
                RecursiveTree tree = fitTree(species, r, "t" + attempt, rowsTall * ASPECT, 0);
                int trunk = Math.max(1, (int) Math.round(tree.shape.trunkThickness));
                int from = col - trunk / 2;
                int to = from + trunk - 1;
                if (!clearForTrunk(reserved, from, to, row)) {
                    continue;
                }
                ForestTree placed = new ForestTree(tree, ForestTree.Layer.MID, (from + to + 1) / 2.0,
                    (floorTop + row + 1) * ASPECT - 0.2, row, t);
                blockTrunk(placed, from, to);
                reserve(reserved, from - 3, to + 3, row - 1, row + 1);
                standing.add(placed);
                register(placed);
                break;
            }
        }
    }

    /** Draws a species: oak, pine and birch with the given chances, otherwise a dead snag. */
    private static RecursiveTree.Shape pickSpecies(Rng r, double oak, double pine, double birch) {
        double roll = r.nextDouble();
        if (roll < oak) {
            return RecursiveTree.Shape.oak();
        }
        if (roll < oak + pine) {
            return RecursiveTree.Shape.pine();
        }
        if (roll < oak + pine + birch) {
            return RecursiveTree.Shape.birch();
        }
        return RecursiveTree.Shape.snag();
    }

    /** The far layer: many small trees standing on the line where the floor meets the dark. */
    private void growFarTrees(Rng treeRng) {
        int count = Math.max(8, width / 5);
        List<ForestTree> grown = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Rng r = treeRng.fork("far" + i);
            double x = (i + r.range(0.1, 0.9)) * width / count;
            double tone = r.nextDouble();
            double rowsTall = floorTop * MathUtil.lerp(0.5, 0.98, tone) * r.range(0.85, 1.15);
            RecursiveTree.Shape species = pickSpecies(r, 0.3, 0.2, 0.38);
            species.trunkLength *= species.leader ? r.range(1.3, 1.8) : r.range(1.8, 2.6);
            RecursiveTree tree = fitTree(species, r, "t", rowsTall * ASPECT, 0);
            grown.add(new ForestTree(tree, ForestTree.Layer.FAR, x, floorTop * ASPECT + tone * 0.9, -1, tone));
        }
        grown.sort((a, b) -> Double.compare(a.tone, b.tone)); // palest (farthest) first
        for (ForestTree t : grown) {
            farTrees.add(t);
            register(t);
        }
    }

    /** One or two huge dark trunks at the very front that frame the picture. */
    private void growNearTrees(Rng treeRng) {
        int count = width >= 100 ? 2 : 1;
        for (int i = 0; i < count; i++) {
            boolean left = (i == 0) != heroLeft; // the first stands on the side away from the hero
            RecursiveTree.Shape s = RecursiveTree.Shape.ancient();
            s.name = "old trunk";
            double thickness = MathUtil.clamp(width * (i == 0 ? 0.05 : 0.034), 3.5, 9.0);
            s.trunkThickness = thickness;
            s.trunkLength = (height + 2) * ASPECT * (i == 0 ? 0.74 : 0.80);
            s.lengthRatio = 0.4;
            s.maxDepth = 4;
            s.minDepth = 3;
            s.spread = 0.95;
            s.upward = 0.0;
            s.thicknessRatio = 0.42;
            s.leafSize = 3.0;
            s.lean = left ? 0.05 : -0.05;
            RecursiveTree tree = RecursiveTree.grow(s, treeRng.fork("near" + i));
            double x = left ? thickness * 0.22 : width - thickness * 0.22;
            ForestTree t = new ForestTree(tree, ForestTree.Layer.NEAR, x, (height + 2) * ASPECT, -1, 1);
            nearTrees.add(t);
            register(t);
            // The trunk rises through every floor row at the edge of the picture; nothing walks behind it.
            BranchNode trunk = tree.root;
            for (int r = 0; r < floorRows; r++) {
                double along = MathUtil.clamp(((floorTop + r + 0.5) * ASPECT - trunk.y0) / (trunk.y1 - trunk.y0), 0, 1);
                double centre = trunk.x0 + (trunk.x1 - trunk.x0) * along;
                double half = MathUtil.lerp(thickness * 1.3, thickness, along) / 2;
                for (int c = (int) Math.floor(centre - half); c <= (int) Math.floor(centre + half); c++) {
                    if (grid.inBounds(c, r) && grid.terrain[r][c] == NavGrid.GROUND) {
                        grid.set(c, r, NavGrid.TREE);
                    }
                }
            }
        }
    }

    private void placeRocks(Rng r, boolean[][] reserved) {
        int wanted = Math.max(3, width / 16);
        for (int attempt = 0; attempt < wanted * 12 && rocks.size() < wanted; attempt++) {
            int row = r.nextInt(floorRows);
            int rockWidth = r.chance(0.4) ? 2 : 1;
            int col = r.rangeInt(2, Math.max(2, width - 4));
            if (clearForTrunk(reserved, col, col + rockWidth - 1, row)) {
                for (int c = col; c < col + rockWidth; c++) {
                    grid.set(c, row, NavGrid.ROCK);
                }
                rocks.add(new Rock(col, row, rockWidth));
                reserve(reserved, col - 2, col + rockWidth + 1, row - 1, row + 1);
            }
        }
    }

    /**
     * Labels every connected walkable region with depth-first search: each
     * still-unlabelled walkable cell starts a traversal, and everything that
     * traversal visits gets the same region id. The largest region is the
     * one the creatures live in, so every destination picked from it is
     * guaranteed to be reachable.
     *
     * @return the number of pushes the search made (one per walkable cell)
     */
    private long labelRegions() {
        GridDfs dfs = new GridDfs(grid);
        boolean started = false;
        int labelled = 0;
        for (int cell = 0; cell < grid.cellCount(); cell++) {
            if (!grid.walkable(cell) || dfs.visited(cell)) {
                continue;
            }
            if (started) {
                dfs.restart(cell);
            } else {
                dfs.start(cell);
                started = true;
            }
            int total = dfs.run();
            int id = regionSizes.size();
            for (int i = labelled; i < total; i++) {
                int c = dfs.visitedCell(i);
                grid.region[grid.rowOf(c)][grid.colOf(c)] = id;
            }
            regionSizes.add(total - labelled);
            labelled = total;
        }
        int best = -1;
        for (int i = 0; i < regionSizes.size(); i++) {
            if (best < 0 || regionSizes.get(i) > regionSizes.get(best)) {
                best = i;
            }
        }
        mainRegion = best;
        if (best >= 0) {
            mainCells = new int[regionSizes.get(best)];
            int n = 0;
            for (int cell = 0; cell < grid.cellCount(); cell++) {
                if (grid.region[grid.rowOf(cell)][grid.colOf(cell)] == best) {
                    mainCells[n++] = cell;
                }
            }
        }
        return dfs.stack().pushes();
    }

    public boolean inMainRegion(int col, int row) {
        return grid.inBounds(col, row) && mainRegion >= 0 && grid.region[row][col] == mainRegion;
    }

    private boolean openGround(int col, int row) {
        return inMainRegion(col, row) && grid.terrain[row][col] == NavGrid.GROUND;
    }

    /** The open main-region ground cell nearest to (col, row), searched ring by ring; -1 if none within reach. */
    private int nearestOpenGround(int col, int row, int reach) {
        for (int radius = 0; radius <= reach; radius++) {
            for (int dr = -radius; dr <= radius; dr++) {
                int span = radius - Math.abs(dr);
                for (int k = 0; k < 2; k++) {
                    int dc = k == 0 ? -span : span;
                    if (openGround(col + dc, row + dr)) {
                        return grid.index(col + dc, row + dr);
                    }
                    if (span == 0) {
                        break;
                    }
                }
            }
        }
        return -1;
    }

    private void placeMushrooms(Rng r, int heroCol, int heroRow) {
        int wanted = MathUtil.clamp(width / 13, 5, 14);
        // A ring at the foot of the great tree, one on each pond's shore, the rest scattered.
        int side = heroLeft ? 1 : -1;
        addCluster(r, nearestOpenGround(heroCol + side * (int) (width * 0.05 + 3), heroRow + 1, 6));
        for (int i = 0; i < waters.size(); i++) {
            WaterBody body = waters.get(i);
            body.shoreCell = findShore(i);
            if (!body.river && body.shoreCell >= 0) {
                int c = grid.colOf(body.shoreCell);
                int row = grid.rowOf(body.shoreCell);
                addCluster(r, nearestOpenGround(c + (r.chance(0.5) ? 2 : -2), row, 4));
            }
        }
        for (int attempt = 0; attempt < 400 && clusters.size() < wanted && mainCells.length > 0; attempt++) {
            addCluster(r, mainCells[r.nextInt(mainCells.length)]);
        }
    }

    private void addCluster(Rng r, int cell) {
        if (cell < 0) {
            return;
        }
        int col = grid.colOf(cell);
        int row = grid.rowOf(cell);
        if (!openGround(col, row) || col < 2 || col > width - 3) {
            return;
        }
        double spacing = Math.max(9, width / 11.0);
        for (MushroomCluster other : clusters) {
            double dx = other.col - col;
            double dy = (other.row - row) * ASPECT;
            if (dx * dx + dy * dy < spacing * spacing) {
                return;
            }
        }
        for (GateSite g : gateSites) {
            if (Math.abs(g.col - col) <= g.halfWidth + 2 && Math.abs(g.row - row) <= 2) {
                return;
            }
        }
        MushroomCluster cluster = new MushroomCluster(col, row);
        cluster.caps.add(new Mushroom(col, row, 2, r.range(0, Math.PI * 2)));
        int extra = r.rangeInt(2, 5);
        for (int attempt = 0; attempt < extra * 4 && cluster.caps.size() <= extra; attempt++) {
            int c = col + r.rangeInt(-3, 3);
            int rr = row + r.rangeInt(-1, 1);
            if (!grid.inBounds(c, rr) || grid.terrain[rr][c] != NavGrid.GROUND) {
                continue;
            }
            boolean taken = false;
            for (Mushroom m : cluster.caps) {
                if (m.col == c && m.row == rr) {
                    taken = true;
                    break;
                }
            }
            if (!taken) {
                cluster.caps.add(new Mushroom(c, rr, r.chance(0.35) ? 1 : 0, r.range(0, Math.PI * 2)));
            }
        }
        clusters.add(cluster);
    }

    /** A main-region cell touching the given body of water, preferring the shore nearest the viewer. */
    private int findShore(int waterId) {
        int best = -1;
        int bestScore = Integer.MIN_VALUE;
        FloodFill.Region region = waters.get(waterId).region;
        for (int r = region.minRow; r <= region.maxRow; r++) {
            for (int c = region.minCol; c <= region.maxCol; c++) {
                if (grid.waterRegion[r][c] != waterId) {
                    continue;
                }
                for (int dir = 0; dir < NavGrid.DIRECTIONS; dir++) {
                    int nc = c + NavGrid.DCOL[dir];
                    int nr = r + NavGrid.DROW[dir];
                    if (openGround(nc, nr)) {
                        int score = nr * 4 - (int) Math.abs(nc - region.centreCol());
                        if (score > bestScore) {
                            bestScore = score;
                            best = grid.index(nc, nr);
                        }
                    }
                }
            }
        }
        return best;
    }

    private void buildPointsOfInterest() {
        for (int i = 0; i < clusters.size(); i++) {
            pois.add(new Poi(Poi.MUSHROOMS, grid.index(clusters.get(i).col, clusters.get(i).row), i));
        }
        for (int i = 0; i < waters.size(); i++) {
            WaterBody body = waters.get(i);
            if (!body.river && body.shoreCell >= 0) {
                pois.add(new Poi(Poi.POND, body.shoreCell, i));
            }
        }
        for (int i = 0; i < gateSites.size(); i++) {
            GateSite g = gateSites.get(i);
            g.approachCell = nearestOpenGround(g.col, g.row + 1, 5);
            if (g.approachCell >= 0) {
                pois.add(new Poi(Poi.GATE, g.approachCell, i));
            }
        }
    }

    /**
     * Builds the coarse waypoint lattice. Each lattice cell stands for one
     * block of the floor and is represented by the open ground cell nearest
     * the block's centre. Two neighbouring waypoints stay connected only if
     * the real walk between them (measured by breadth-first search on the
     * floor) is short; otherwise the edge is closed - the river is in the way.
     */
    private void buildLattice() {
        for (int lr = 0; lr < lattice.rows; lr++) {
            for (int lc = 0; lc < lattice.cols; lc++) {
                int col = Math.min(width - 1, lc * latticeStepCols + latticeStepCols / 2);
                int row = Math.min(floorRows - 1, lr * latticeStepRows + latticeStepRows / 2);
                int found = -1;
                int bestD = Integer.MAX_VALUE;
                for (int r = lr * latticeStepRows; r < Math.min(floorRows, (lr + 1) * latticeStepRows); r++) {
                    for (int c = lc * latticeStepCols; c < Math.min(width, (lc + 1) * latticeStepCols); c++) {
                        int d = Math.abs(c - col) + Math.abs(r - row) * 2;
                        if (openGround(c, r) && d < bestD) {
                            bestD = d;
                            found = grid.index(c, r);
                        }
                    }
                }
                latticeCell[lattice.index(lc, lr)] = found;
                if (found < 0) {
                    lattice.set(lc, lr, NavGrid.ROCK);
                }
            }
        }
        for (int node = 0; node < lattice.cellCount(); node++) {
            if (latticeCell[node] < 0) {
                continue;
            }
            for (int dir = 1; dir <= 2; dir++) { // right and down; closing an edge closes both directions
                int other = lattice.neighbour(node, dir);
                if (other < 0) {
                    continue;
                }
                int a = latticeCell[node];
                int b = latticeCell[other];
                int direct = Math.abs(grid.colOf(a) - grid.colOf(b)) + Math.abs(grid.rowOf(a) - grid.rowOf(b));
                hopBfs.start(a, b);
                if (!hopBfs.run() || hopBfs.pathSteps() > direct * 2 + 6) {
                    lattice.closeEdge(node, dir);
                }
            }
        }
    }

    private Creature spawnCreature(int index) {
        int cell = -1;
        // Spread the creatures over the floor: each starts in its own slice of the main region.
        if (mainCells.length > 0) {
            int slice = mainCells.length / creaturesWanted();
            for (int attempt = 0; attempt < 40 && cell < 0; attempt++) {
                int candidate = mainCells[Math.min(mainCells.length - 1,
                    index * slice + creatureRng.nextInt(Math.max(1, slice)))];
                if (grid.terrain[grid.rowOf(candidate)][grid.colOf(candidate)] == NavGrid.GROUND) {
                    cell = candidate;
                }
            }
            if (cell < 0) {
                cell = mainCells[index % mainCells.length];
            }
        } else {
            cell = 0;
        }
        return new Creature(index + 1, cell, grid, lattice, pois.size(),
            creatureRng.range(1.9, 3.0), creatureRng.range(0.009, 0.015),
            Math.max(10, width * creatureRng.range(0.09, 0.14)),
            creatureRng.range(0.45, 1.0), creatureRng.range(0, Math.PI * 2));
    }

    private int creaturesWanted() {
        return MathUtil.clamp((int) Math.round(width / 30.0 * quality.scale), 3, 7);
    }

    private void buildAttractors() {
        for (MushroomCluster cluster : clusters) {
            attractors.add(new Attractor(cluster.col + 0.5, floorTop + cluster.row - 1.0, 5.5, 1.0, true));
        }
        for (WaterBody body : waters) {
            if (!body.river) {
                attractors.add(new Attractor(body.region.centreCol() + 0.5, floorTop + body.region.centreRow() - 0.6,
                    3.5 + Math.sqrt(body.region.size), 1.6, false));
            }
        }
        attractors.add(new Attractor(hero.crownX, hero.crownY / ASPECT + 1.5, Math.max(7, width * 0.07), 2.2, false));
        attractors.add(new Attractor(hero.baseX, floorTop + hero.gridRow - 1.5, 6, 1.0, false));
        for (GateSite g : gateSites) {
            attractors.add(new Attractor(g.col + 0.5, floorTop + g.row - 1.0, 4.5, 0.5, false));
        }
        for (Ford f : fords) {
            attractors.add(new Attractor((f.colFrom + f.colTo) / 2.0, floorTop + f.row - 1.0, 5, 0.6, false));
        }
    }

    // ------------------------------------------------------------------ update

    @Override
    public void update(double dt) {
        time += dt;
        steps++;
        atmosphere.update(dt);

        // Run every event that has come due. O(1) to check, O(log n) to remove.
        WorldEvent due;
        while ((due = events.pollDue(time)) != null) {
            execute(due);
        }
        fogOffset += atmosphere.wind * dt * 0.03;

        for (GateSite g : gateSites) {
            double idle = 0.22 + 0.06 * Math.sin(time * 0.5 + g.col);
            g.energy = MathUtil.approach(g.energy, time < g.activeUntil ? 1.0 : idle, 0.7, dt);
        }
        syncGates();

        // Wind: branch end points are recomputed down each hierarchy, so twigs and leaves follow their limbs.
        for (int i = 0; i < standing.size(); i++) {
            standing.get(i).pose(time, atmosphere.wind);
        }
        for (int i = 0; i < nearTrees.size(); i++) {
            nearTrees.get(i).pose(time, atmosphere.wind);
        }

        updatePulse();
        for (Creature c : creatures) {
            updateCreature(c, dt);
        }
        steerFireflies(dt);
        emit(dt);
        particles.update(dt, time, atmosphere.wind, width, height, height + 8);
    }

    private void syncGates() {
        for (GateSite g : gateSites) {
            g.gate.x = g.col + 0.5;
            g.gate.y = floorTop + g.row - (g.tall - 1) / 2.0;
            g.gate.energy = g.energy;
        }
    }

    private void execute(WorldEvent e) {
        ForestEvent type = (ForestEvent) e.type;
        switch (type) {
            case FIREFLY_EMERGENCE:
                emergenceAt = MathUtil.clamp((int) e.magnitude, 0, attractors.size() - 1);
                emergencePending += quality.scaled(26, 12);
                emergenceTimer = 0;
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(34, 60), randomAttractor(), true);
                }
                break;
            case FOG_SHIFT:
                atmosphere.fogTarget = e.magnitude;
                if (e.recurring) {
                    double next = e.magnitude > 0.5 ? eventRng.range(0.12, 0.3) : eventRng.range(0.7, 0.95);
                    events.schedule(type, time + eventRng.range(30, 55), next, true);
                }
                break;
            case WIND_CHANGE:
                atmosphere.windTarget = e.magnitude;
                if (e.recurring) {
                    double next = (eventRng.chance(0.5) ? 1 : -1) * eventRng.range(0.3, 2.4);
                    events.schedule(type, time + eventRng.range(22, 44), next, true);
                }
                break;
            case BIO_PULSE:
                startPulse((int) e.magnitude);
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(38, 64), randomCluster(), true);
                }
                break;
            case MIGRATION:
                for (Creature c : creatures) {
                    c.pendingMigration = true;
                }
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(70, 110), 1, true);
                }
                break;
            case LIGHT_CHANGE:
                atmosphere.moonlightTarget = e.magnitude;
                if (e.recurring) {
                    double next = e.magnitude > 1 ? eventRng.range(0.7, 0.88) : eventRng.range(1.1, 1.28);
                    events.schedule(type, time + eventRng.range(40, 70), next, true);
                }
                break;
            case GATE_STIR:
                int which = MathUtil.clamp((int) (e.magnitude / 100), 0, gateSites.size() - 1);
                gateSites.get(which).activeUntil = time + (e.magnitude - which * 100.0);
                if (e.recurring) {
                    events.schedule(type, time + eventRng.range(50, 85),
                        gateMagnitude(1 - which, eventRng.range(9, 14)), true);
                }
                break;
            default:
                break;
        }
        eventLog.addFirst(String.format("%.1fs %s", time, type.description));
        while (eventLog.size() > 4) {
            eventLog.removeLast();
        }
    }

    /** A gate event's magnitude carries both which gate stirs and for how long: gate x 100 + seconds. */
    private static double gateMagnitude(int gate, double seconds) {
        return gate * 100.0 + seconds;
    }

    private int randomCluster() {
        return clusters.isEmpty() ? 0 : eventRng.nextInt(clusters.size());
    }

    private int randomAttractor() {
        return attractors.isEmpty() ? 0 : eventRng.nextInt(attractors.size());
    }

    // ------------------------------------------------------------------- pulse

    private void startPulse(int cluster) {
        if (clusters.isEmpty()) {
            return;
        }
        pulseOrigin = MathUtil.clamp(cluster, 0, clusters.size() - 1);
        pulseStart = time;
        clusters.get(pulseOrigin).flareTime = time;
        // The light draws every waking creature toward the ring it came from.
        for (Creature c : creatures) {
            if (c.state != Creature.State.REST) {
                c.pendingPoi = pulseOrigin; // clusters are the first points of interest, in the same order
            }
        }
    }

    public boolean pulseActive() {
        return pulseRadius() < pulseReach + PULSE_WIDTH;
    }

    /** Radius the pulse wave has reached, in square units. */
    public double pulseRadius() {
        return (time - pulseStart) * PULSE_SPEED;
    }

    /** 0..1 strength of the pulse wave at a floor position (grid column and row). */
    public double pulseAt(double col, double row) {
        if (clusters.isEmpty()) {
            return 0;
        }
        MushroomCluster origin = clusters.get(pulseOrigin);
        double dx = col - origin.col;
        double dy = (row - origin.row) * ASPECT;
        double radius = pulseRadius();
        double off = Math.abs(Math.sqrt(dx * dx + dy * dy) - radius) / PULSE_WIDTH;
        if (off >= 1) {
            return 0;
        }
        double fade = 1 - 0.75 * Math.min(1, radius / pulseReach);
        return (1 - off) * (1 - off) * fade;
    }

    /** As the wave passes each mushroom ring, the ring flares. */
    private void updatePulse() {
        if (!pulseActive()) {
            return;
        }
        MushroomCluster origin = clusters.get(pulseOrigin);
        double radius = pulseRadius();
        for (MushroomCluster c : clusters) {
            double dx = c.col - origin.col;
            double dy = (c.row - origin.row) * ASPECT;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (d <= radius && c.flareTime < pulseStart) {
                c.flareTime = time;
            }
        }
    }

    /** 0..1 extra glow of a mushroom ring from the last pulse that reached it; fades over a few seconds. */
    public double flare(MushroomCluster c) {
        double age = time - c.flareTime;
        return age < 0 || age > 4 ? 0 : (1 - age / 4) * (1 - age / 4);
    }

    // --------------------------------------------------------------- creatures

    private void updateCreature(Creature c, double dt) {
        if (c.nextCell >= 0) {
            boolean vertical = grid.rowOf(c.nextCell) != grid.rowOf(c.cell);
            double pace = c.speed * (0.55 + 0.45 * c.energy); // tired creatures slow down
            if (grid.terrain[grid.rowOf(c.nextCell)][grid.colOf(c.nextCell)] == NavGrid.FORD) {
                pace *= 0.6; // careful on the stones
            }
            c.stepT += pace * dt / (vertical ? ASPECT : 1);
            c.energy = Math.max(0, c.energy - c.fatigue * dt);
            if (c.stepT >= 1) {
                c.cell = c.nextCell;
                c.nextCell = -1;
                c.stepT = 0;
            }
        }
        if (c.nextCell < 0) {
            decide(c, dt);
            if (c.nextCell < 0 && c.hasRoute()
                && (c.state == Creature.State.EXPLORE || c.state == Creature.State.SEEK)) {
                c.nextCell = c.path[++c.pathPosition];
                int dc = grid.colOf(c.nextCell) - grid.colOf(c.cell);
                if (dc != 0) {
                    c.facing = dc;
                }
            }
        }
        double fromCol = grid.colOf(c.cell);
        double fromRow = grid.rowOf(c.cell);
        if (c.nextCell >= 0) {
            c.x = fromCol + (grid.colOf(c.nextCell) - fromCol) * c.stepT;
            c.y = fromRow + (grid.rowOf(c.nextCell) - fromRow) * c.stepT;
        } else {
            c.x = fromCol;
            c.y = fromRow;
        }
    }

    /** Called whenever a creature stands on a cell: runs its state machine and, if it should walk, plans a route. */
    private void decide(Creature c, double dt) {
        if (c.pendingMigration) {
            c.pendingMigration = false;
            if (c.state != Creature.State.REST) {
                migrate(c);
            }
        }
        if (c.pendingPoi >= 0) {
            int poi = c.pendingPoi;
            c.pendingPoi = -1;
            if (c.state != Creature.State.REST && poi < pois.size()) {
                seek(c, poi);
            }
        }
        switch (c.state) {
            case REST:
                c.energy = Math.min(1, c.energy + 0.075 * dt);
                if (c.energy >= 0.9) {
                    c.state = Creature.State.EXPLORE;
                }
                break;
            case FEED:
                c.energy = Math.min(1, c.energy + 0.04 * dt);
                c.stateTimer -= dt;
                if (c.stateTimer <= 0) {
                    c.state = Creature.State.EXPLORE;
                }
                break;
            case SEEK:
                if (c.energy < 0.08) {
                    rest(c);
                } else if (!c.hasRoute()) {
                    if (c.goalPoi >= 0 && c.cell == pois.get(c.goalPoi).cell) {
                        c.poiVisited[c.goalPoi] = time;
                        c.state = Creature.State.FEED;
                        c.stateTimer = creatureRng.range(4, 9);
                    } else {
                        c.state = Creature.State.EXPLORE;
                    }
                    c.goalPoi = -1;
                    c.migrating = false;
                    c.clearRoute();
                }
                break;
            case EXPLORE:
            default:
                if (c.energy < 0.14) {
                    rest(c);
                    break;
                }
                // Awareness: a hungry creature that notices something nearby goes to it.
                if (c.energy < 0.6) {
                    int noticed = noticePoi(c);
                    if (noticed >= 0 && seek(c, noticed)) {
                        break;
                    }
                }
                if (!c.hasRoute()) {
                    if (creatureRng.chance(0.05)) {
                        int far = creatureRng.nextInt(Math.max(1, pois.size()));
                        if (far < pois.size() && time - c.poiVisited[far] > 40 && seek(c, far)) {
                            break;
                        }
                    }
                    nextWaypoint(c);
                }
                break;
        }
    }

    private void rest(Creature c) {
        c.state = Creature.State.REST;
        c.restCount++;
        c.goalPoi = -1;
        c.goalCell = -1;
        c.migrating = false;
        c.clearRoute();
    }

    /** The nearest point of interest within the creature's awareness radius that it has not visited lately. */
    private int noticePoi(Creature c) {
        int best = -1;
        double bestD = c.awareness * c.awareness;
        double col = grid.colOf(c.cell);
        double row = grid.rowOf(c.cell);
        for (int i = 0; i < pois.size(); i++) {
            if (time - c.poiVisited[i] < 45) {
                continue;
            }
            Poi p = pois.get(i);
            double dx = grid.colOf(p.cell) - col;
            double dy = (grid.rowOf(p.cell) - row) * ASPECT;
            double d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** Plans a shortest path to a point of interest with the creature's own breadth-first search. */
    private boolean seek(Creature c, int poi) {
        int goal = pois.get(poi).cell;
        if (goal == c.cell) {
            c.poiVisited[poi] = time;
            return false;
        }
        if (!route(c, c.bfs, goal)) {
            return false;
        }
        c.state = Creature.State.SEEK;
        c.goalPoi = poi;
        c.searches++;
        return true;
    }

    /** Sends a creature to a random open cell on the other bank of the river. */
    private void migrate(Creature c) {
        if (mainCells.length == 0) {
            return;
        }
        boolean left = grid.colOf(c.cell) < riverCentre[grid.rowOf(c.cell)];
        for (int attempt = 0; attempt < 40; attempt++) {
            int goal = mainCells[creatureRng.nextInt(mainCells.length)];
            int col = grid.colOf(goal);
            int row = grid.rowOf(goal);
            boolean goalLeft = col < riverCentre[row];
            if (goalLeft != left && grid.terrain[row][col] == NavGrid.GROUND
                && Math.abs(col - riverCentre[row]) > riverHalf[row] + 3) {
                if (route(c, c.bfs, goal)) {
                    c.state = Creature.State.SEEK;
                    c.goalPoi = -1;
                    c.migrating = true;
                    c.searches++;
                }
                return;
            }
        }
    }

    /** Runs a breadth-first search from where the creature stands and stores the path as its route. */
    private boolean route(Creature c, GridBfs bfs, int goal) {
        bfs.start(c.cell, goal);
        pathSearches++;
        boolean found = bfs.run();
        lastSearchVisited = bfs.visitedCount();
        lastSearchSteps = bfs.pathSteps();
        if (!found) {
            return false;
        }
        c.pathLength = bfs.path(c.path);
        c.pathPosition = 0;
        c.goalCell = goal;
        c.lastPathSteps = bfs.pathSteps();
        return true;
    }

    /**
     * EXPLORE: advances the creature's depth-first search of the waypoint
     * lattice by one step and walks it to wherever the search now stands -
     * forward onto a new waypoint, or back along its stack from a dead end.
     */
    private void nextWaypoint(Creature c) {
        GridDfs dfs = c.dfs;
        int target;
        if (dfs.startCell() < 0) {
            target = nearestWaypoint(c, false);
            if (target < 0) {
                return;
            }
            dfs.start(target);
        } else if (!dfs.finished() && latticeCell[dfs.current()] != c.cell) {
            target = dfs.current(); // it wandered off to feed or rest: return to the top of the stack first
        } else {
            int result = dfs.step();
            if (result != GridDfs.DONE && !dfs.finished()) {
                target = dfs.current();
            } else {
                // This connected part of the lattice is finished. Start again from an unvisited
                // waypoint if one is left (the other bank), otherwise begin a new round.
                target = nearestWaypoint(c, true);
                if (target >= 0) {
                    dfs.restart(target);
                } else {
                    target = nearestWaypoint(c, false);
                    if (target < 0) {
                        return;
                    }
                    c.explorationRounds++;
                    dfs.start(target);
                }
            }
        }
        int goal = latticeCell[target];
        if (goal != c.cell) {
            route(c, hopBfs, goal);
        }
    }

    /** The nearest waypoint to a creature; with {@code unvisitedOnly}, the nearest its search has not visited. */
    private int nearestWaypoint(Creature c, boolean unvisitedOnly) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        double col = grid.colOf(c.cell);
        double row = grid.rowOf(c.cell);
        for (int node = 0; node < latticeCell.length; node++) {
            int cell = latticeCell[node];
            if (cell < 0 || (unvisitedOnly && c.dfs.visited(node))) {
                continue;
            }
            double dx = grid.colOf(cell) - col;
            double dy = (grid.rowOf(cell) - row) * ASPECT;
            double d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = node;
            }
        }
        return best;
    }

    public Creature selected() {
        return creatures[selectedCreature];
    }

    // --------------------------------------------------------------- fireflies

    /**
     * Copies every firefly's position into arrays (in list order) and rebuilds
     * the spatial hash from them. O(n).
     */
    private void indexFireflies() {
        fireflyHash.clear();
        int n = 0;
        for (ParticleList.Node node = particles.list.head(); node != null; node = node.next) {
            Particle p = node.particle;
            if (p.type != ParticleType.FREE || n >= flyX.length) {
                continue;
            }
            flyX[n] = p.x;
            flyY[n] = p.y * ASPECT;
            fireflyHash.insert(n, flyX[n], flyY[n]);
            n++;
        }
        flyCount = n;
        if (selectedFly >= n) {
            selectedFly = 0;
        }
    }

    /**
     * Steers every firefly by walking the particle linked list. Each one
     * wanders on its own slow rhythm, is drawn toward its home (a mushroom
     * ring, a pond, the great tree...), leans with the wind, and is pushed
     * away from neighbours closer than {@link #SEPARATION} - found through
     * the spatial hash instead of testing every pair.
     */
    private void steerFireflies(double dt) {
        indexFireflies();
        int n = flyCount;
        long candidates = 0;
        long separations = 0;
        double wind = atmosphere.wind;
        boolean pulse = pulseActive();
        double top = 1.2;
        double bottom = height - 1.3;
        int i = 0;
        for (ParticleList.Node node = particles.list.head(); node != null && i < n; node = node.next) {
            Particle p = node.particle;
            if (p.type != ParticleType.FREE) {
                continue;
            }
            double px = flyX[i];
            double py = flyY[i];
            // Wander: two slow sines of its own plus a gentle shared flow field.
            double ax = Math.cos(time * 0.6 + p.phase * 13.0) * 0.9
                + (noise.value2(p.x * 0.07 + time * 0.05, p.y * 0.21) - 0.5) * 1.8;
            double ay = Math.sin(time * 0.8 + p.phase * 7.0) * 0.9
                + (noise.value2(p.x * 0.07 + 40, p.y * 0.21 - time * 0.05) - 0.5) * 1.8;
            // Home: a spring that only pulls once the firefly has strayed outside its home radius.
            int home = p.tag & 0xFF;
            if (home < attractors.size()) {
                Attractor a = attractors.get(home);
                double dx = a.x - px;
                double dy = a.y * ASPECT - py;
                double d = Math.sqrt(dx * dx + dy * dy);
                if (d > a.radius) {
                    double pull = Math.min(2.4, (d - a.radius) * 0.35) / d;
                    ax += dx * pull;
                    ay += dy * pull;
                }
            }
            // Separation from the neighbours the hash returns.
            int found = fireflyHash.query(px, py, SEPARATION, neighbourBuffer);
            candidates += found;
            for (int k = 0; k < found; k++) {
                int j = neighbourBuffer[k];
                if (j == i) {
                    continue;
                }
                double ddx = px - flyX[j];
                double ddy = py - flyY[j];
                double d2 = ddx * ddx + ddy * ddy;
                if (d2 < SEPARATION * SEPARATION && d2 > 1e-9) {
                    double d = Math.sqrt(d2);
                    double push = (1 - d / SEPARATION) * 3.2 / d;
                    ax += ddx * push;
                    ay += ddy * push;
                    separations++;
                }
            }
            ax += wind * 0.45;
            // Soft walls keep the swarm inside the picture.
            if (p.x < 2) {
                ax += (2 - p.x) * 2;
            } else if (p.x > width - 3) {
                ax -= (p.x - (width - 3)) * 2;
            }
            if (p.y < top) {
                ay += (top - p.y) * 4;
            } else if (p.y > bottom) {
                ay -= (p.y - bottom) * 4;
            }
            double vx = (p.vx + ax * dt) * (1 - 1.4 * dt);
            double vy = (p.vy * ASPECT + ay * dt) * (1 - 1.4 * dt);
            double speed = Math.sqrt(vx * vx + vy * vy);
            if (speed > 3.2) {
                vx *= 3.2 / speed;
                vy *= 3.2 / speed;
            }
            p.vx = vx;
            p.vy = vy / ASPECT;

            // Light: each firefly pulses at its own frequency and fades in and out over its life.
            double u = p.age / p.life;
            double frequency = 0.7 + 1.9 * fraction(p.phase * 7.31);
            double blink = Math.max(0, Math.sin(time * frequency + p.phase * 40));
            double light = MathUtil.envelope(u, 0.1, 0.18) * (0.1 + 0.9 * blink * blink);
            if (pulse && p.y >= floorTop - 3) {
                light = Math.min(1, light + 0.8 * pulseAt(p.x, p.y - floorTop));
            }
            p.brightness = light;
            i++;
        }
        lastQueries = n;
        lastCandidates = candidates;
        lastSeparations = separations;
    }

    private static double fraction(double v) {
        return v - Math.floor(v);
    }

    /** Keeps the population near its target (natural death is replaced gradually) and feeds emergences. */
    private void emit(double dt) {
        int deficit = fireflyTarget - particles.count(ParticleType.FREE);
        if (deficit > 0 && fireflyRng.chance(dt * Math.min(24, 1 + deficit * 0.5))) {
            spawnFirefly(pickAttractor(), 0, false);
        }
        if (emergencePending > 0) {
            emergenceTimer -= dt;
            while (emergenceTimer <= 0 && emergencePending > 0) {
                spawnFirefly(emergenceAt, 0, true);
                emergencePending--;
                emergenceTimer += 0.08;
            }
        }
        for (GateSite g : gateSites) {
            if (g.energy > 0.45 && fireflyRng.chance(dt * g.energy * 9)) {
                double angle = fireflyRng.range(0, Math.PI * 2);
                particles.spawn(ParticleType.PORTAL_SPARK,
                    g.gate.x + Math.cos(angle) * (g.halfWidth + 0.5), g.gate.y + Math.sin(angle) * 0.8,
                    Math.cos(angle) * 2.2, Math.sin(angle) * 0.9, fireflyRng.range(1.2, 2.6),
                    fireflyRng.chance(0.3) ? Glyphs.SPARK : Glyphs.DOT,
                    g.ring ? ForestPalette.HOLLOW_GATE : ForestPalette.MOON_GATE, fireflyRng.nextDouble());
            }
        }
    }

    /** Picks a home for a new firefly: an attractor chosen by weight, or 255 for a free roamer. */
    private int pickAttractor() {
        if (attractors.isEmpty() || fireflyRng.chance(0.16)) {
            return 255;
        }
        double total = 0;
        for (Attractor a : attractors) {
            total += a.weight;
        }
        double roll = fireflyRng.range(0, total);
        for (int i = 0; i < attractors.size(); i++) {
            roll -= attractors.get(i).weight;
            if (roll <= 0) {
                return Math.min(254, i);
            }
        }
        return Math.min(254, attractors.size() - 1);
    }

    private void spawnFirefly(int home, double ageFraction, boolean rising) {
        double x;
        double y;
        boolean cyan;
        if (home < attractors.size()) {
            Attractor a = attractors.get(home);
            double angle = fireflyRng.range(0, Math.PI * 2);
            double distance = a.radius * Math.sqrt(fireflyRng.nextDouble()) * (rising ? 0.35 : 1.0);
            x = a.x + Math.cos(angle) * distance;
            y = a.y + Math.sin(angle) * distance / ASPECT + (rising ? 1.0 : 0);
            cyan = fireflyRng.chance(a.cool ? 0.3 : 0.08);
        } else {
            home = 255;
            x = fireflyRng.range(2, width - 2);
            y = fireflyRng.range(Math.max(1, floorTop - 5), height - 1.5);
            cyan = fireflyRng.chance(0.08);
        }
        x = MathUtil.clamp(x, 1, width - 2);
        y = MathUtil.clamp(y, 1, height - 1.4);
        Particle p = particles.spawn(ParticleType.FREE, x, y,
            fireflyRng.range(-0.4, 0.4), rising ? -fireflyRng.range(0.5, 1.3) : fireflyRng.range(-0.15, 0.15),
            rising ? fireflyRng.range(10, 20) : fireflyRng.range(18, 46), Glyphs.DOT,
            cyan ? ForestPalette.FIREFLY_CYAN : ForestPalette.FIREFLY, fireflyRng.nextDouble());
        if (p != null) {
            p.tag = home | (cyan ? 0x100 : 0);
            p.age = p.life * ageFraction;
        }
    }

    // ----------------------------------------------------------- DreamWorld API

    @Override
    public void render(Compositor compositor, FrameBuffer target) {
        painter.render(this, compositor, target);
    }

    @Override
    public boolean triggerEvent(String name) {
        ForestEvent type = ForestEvent.fromCommand(name);
        if (type == null) {
            return false;
        }
        double magnitude;
        manualCounter++;
        switch (type) {
            case FIREFLY_EMERGENCE:
                magnitude = attractors.isEmpty() ? 0 : manualCounter % attractors.size();
                break;
            case FOG_SHIFT:
                magnitude = atmosphere.fogTarget > 0.5 ? 0.12 : 0.92;
                break;
            case WIND_CHANGE:
                magnitude = atmosphere.windTarget >= 0 ? -2.0 : 2.0;
                break;
            case BIO_PULSE:
                magnitude = clusters.isEmpty() ? 0 : manualCounter % clusters.size();
                break;
            case MIGRATION:
                magnitude = 1;
                break;
            case LIGHT_CHANGE:
                magnitude = atmosphere.moonlightTarget > 1 ? 0.75 : 1.25;
                break;
            default:
                magnitude = gateMagnitude(manualCounter % 2, 10);
                break;
        }
        // Even manual events go through the priority queue: due "now", run on the next step.
        events.schedule(type, time, magnitude, false);
        return true;
    }

    @Override
    public List<String> eventNames() {
        List<String> names = new ArrayList<>();
        for (ForestEvent e : ForestEvent.values()) {
            names.add(e.command);
        }
        return names;
    }

    @Override
    public boolean setWeather(String name) {
        if ("fog".equalsIgnoreCase(name)) {
            atmosphere.fogTarget = 0.95;
            return true;
        }
        if ("clear".equalsIgnoreCase(name)) {
            atmosphere.fogTarget = 0.06;
            return true;
        }
        return false;
    }

    @Override
    public List<Gate> gates() {
        return gates;
    }

    @Override
    public void awakenGate(String target) {
        for (GateSite g : gateSites) {
            if (g.gate.target.equals(target)) {
                g.activeUntil = time + 8;
            }
        }
    }

    @Override
    public String tagline() {
        return "an old wood that glows when no one is looking";
    }

    @Override
    public ParticleSystem particles() {
        return particles;
    }

    @Override
    public EventScheduler events() {
        return events;
    }

    @Override
    public Iterable<String> recentEvents() {
        return eventLog;
    }

    @Override
    public int[] eventAnchor(WorldEvent next) {
        ForestEvent type = next.type instanceof ForestEvent ? (ForestEvent) next.type : ForestEvent.LIGHT_CHANGE;
        switch (type) {
            case FIREFLY_EMERGENCE: {
                if (attractors.isEmpty()) {
                    break;
                }
                Attractor a = attractors.get(MathUtil.clamp((int) next.magnitude, 0, attractors.size() - 1));
                return new int[] {MathUtil.clamp((int) a.x, 0, width - 1), MathUtil.clamp((int) a.y, 0, height - 1)};
            }
            case FOG_SHIFT:
                return new int[] {(int) (width * (heroLeft ? 0.6 : 0.4)), Math.max(0, floorTop - 2)};
            case WIND_CHANGE:
                return new int[] {MathUtil.clamp((int) hero.crownX, 0, width - 1),
                    MathUtil.clamp((int) (hero.crownY / ASPECT), 1, height - 1)};
            case BIO_PULSE: {
                if (clusters.isEmpty()) {
                    break;
                }
                MushroomCluster c = clusters.get(MathUtil.clamp((int) next.magnitude, 0, clusters.size() - 1));
                return new int[] {c.col, floorTop + c.row};
            }
            case MIGRATION: {
                if (fords.isEmpty()) {
                    break;
                }
                Ford f = fords.get(0);
                return new int[] {(f.colFrom + f.colTo) / 2, floorTop + f.row};
            }
            case GATE_STIR: {
                GateSite g = gateSites.get(MathUtil.clamp((int) (next.magnitude / 100), 0, gateSites.size() - 1));
                return new int[] {g.col, (int) g.gate.y};
            }
            default:
                break;
        }
        return new int[] {width / 2, Math.max(0, floorTop - 1)};
    }

    @Override
    public void describeStats(List<String> lines) {
        int rivers = 0;
        for (WaterBody b : waters) {
            if (b.river) {
                rivers++;
            }
        }
        lines.add("Trees          " + treeCount());
        lines.add("Branch nodes   " + branchNodes);
        lines.add("Deepest branch " + deepestBranch);
        lines.add("Creatures      " + creatures.length);
        lines.add("Fireflies      " + particles.count(ParticleType.FREE));
        lines.add("BFS searches   " + pathSearches);
        lines.add("  last visited " + lastSearchVisited + " cells");
        lines.add("Water regions  " + waters.size() + " (" + rivers + " river)");
        lines.add("Flood filled   " + waterFill.processed() + " cells");
        lines.add("Hash queries   " + lastQueries + " / step");
    }

    @Override
    public String command(String[] words) {
        if (words.length >= 1 && "creature".equals(words[0])) {
            if (words.length >= 2 && "next".equals(words[1])) {
                selectedCreature = (selectedCreature + 1) % creatures.length;
            } else if (words.length >= 2) {
                try {
                    int wanted = Integer.parseInt(words[1]);
                    if (wanted < 1 || wanted > creatures.length) {
                        return "creatures are numbered 1 to " + creatures.length;
                    }
                    selectedCreature = wanted - 1;
                } catch (NumberFormatException e) {
                    return "usage: creature next | creature <number>";
                }
            }
            Creature c = selected();
            return String.format("creature #%d of %d - %s, energy %.0f%%", c.id, creatures.length, c.state.word,
                c.energy * 100);
        }
        return null;
    }

    @Override
    public List<String> helpLines() {
        List<String> lines = new ArrayList<>();
        lines.add("creature next         follow the next forest creature");
        return lines;
    }

    public int treeCount() {
        return farTrees.size() + standing.size() + nearTrees.size();
    }

    public int branchNodeCount() {
        return branchNodes;
    }

    /** Calls of the recursive generator that produced the trees now standing. */
    public int treeRecursiveCalls() {
        return treeCalls;
    }

    public int deepestBranch() {
        return deepestBranch;
    }

    /** Breadth-first searches run by the creatures since the dream began. */
    public long pathSearches() {
        return pathSearches;
    }

    public int lastSearchVisited() {
        return lastSearchVisited;
    }

    public int lastSearchSteps() {
        return lastSearchSteps;
    }

    public Quality quality() {
        return quality;
    }

    public ForestTree selectedTreeObject() {
        return standing.get(MathUtil.clamp(selectedTree, 0, standing.size() - 1));
    }

    @Override
    public long stateHash() {
        long h = seed ^ 0x3C6EF372FE94F82BL;
        h = mix(h, steps);
        h = mix(h, Double.doubleToLongBits(time));
        for (Creature c : creatures) {
            h = mix(h, c.cell);
            h = mix(h, c.nextCell);
            h = mix(h, Double.doubleToLongBits(c.x));
            h = mix(h, Double.doubleToLongBits(c.y));
            h = mix(h, Double.doubleToLongBits(c.energy));
            h = mix(h, c.state.ordinal());
            h = mix(h, c.goalCell);
            h = mix(h, c.dfs.visitedCount());
            h = mix(h, c.searches);
        }
        for (ParticleList.Node n = particles.list.head(); n != null; n = n.next) {
            h = mix(h, n.particle.id);
            h = mix(h, Double.doubleToLongBits(n.particle.x));
            h = mix(h, Double.doubleToLongBits(n.particle.y));
        }
        h = mix(h, Double.doubleToLongBits(atmosphere.wind));
        h = mix(h, Double.doubleToLongBits(atmosphere.fog));
        h = mix(h, Double.doubleToLongBits(atmosphere.moonlight));
        for (GateSite g : gateSites) {
            h = mix(h, Double.doubleToLongBits(g.energy));
        }
        h = mix(h, Double.doubleToLongBits(pulseStart));
        h = mix(h, pulseOrigin);
        h = mix(h, events.size());
        if (events.peek() != null) {
            h = mix(h, Double.doubleToLongBits(events.peek().time));
        }
        h = mix(h, events.executed());
        h = mix(h, pathSearches);
        h = mix(h, Double.doubleToLongBits(hero.tree.nodes.get(hero.tree.nodeCount() - 1).x1));
        h = mix(h, creatureRng.state());
        h = mix(h, fireflyRng.state());
        h = mix(h, eventRng.state());
        return h;
    }

    /** Fingerprint of the generated (static) forest only: terrain, trees, mushrooms, regions. */
    public long generationHash() {
        long h = seed;
        for (int r = 0; r < floorRows; r++) {
            for (int c = 0; c < width; c++) {
                h = mix(h, grid.terrain[r][c] * 31L + grid.region[r][c] * 7L + grid.waterRegion[r][c]);
            }
        }
        h = mix(h, branchNodes);
        for (ForestTree t : standing) {
            h = mix(h, Double.doubleToLongBits(t.baseX));
            h = mix(h, t.tree.nodeCount());
        }
        for (MushroomCluster c : clusters) {
            h = mix(h, c.col * 131L + c.row);
        }
        return h;
    }

    private static long mix(long h, long v) {
        h ^= v + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h * 0xBF58476D1CE4E5B9L;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "The Silent Forest";
    }

    @Override
    public long seed() {
        return seed;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public double time() {
        return time;
    }

    @Override
    public long steps() {
        return steps;
    }

    @Override
    public int particleCount() {
        return particles.size();
    }

    /** Creatures plus every tree. */
    @Override
    public int entityCount() {
        return creatures.length + treeCount();
    }

    @Override
    public int scheduledEventCount() {
        return events.size();
    }
}
