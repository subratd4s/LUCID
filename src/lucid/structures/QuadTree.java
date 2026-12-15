package lucid.structures;

/**
 * Hand-written quadtree over a square region of the plane: the spatial
 * partition behind the Barnes-Hut gravity of The Cosmic Void.
 *
 * Every node covers a square. A node is one of three things:
 *
 *   empty leaf     no body has landed here yet
 *   leaf           exactly one body (or, only at the maximum depth, a short
 *                  chain of bodies that could not be separated)
 *   internal node  its square is split into four equal quadrants; children
 *                  are created lazily, so an empty quadrant is simply null
 *
 * Every node also keeps the number of bodies below it, their total mass and
 * their centre of mass. That is what lets Barnes-Hut treat a whole distant
 * node as one heavy point.
 *
 * The bodies themselves are not stored here. The tree works on three parallel
 * arrays (x, y, mass) owned by the caller and refers to a body by its index
 * in those arrays, so building the tree copies nothing.
 *
 *   insert one body   O(depth)       about O(log n) for well spread bodies
 *   build             O(n log n)     typical; O(n * MAX_DEPTH) worst case
 *   memory            O(n) nodes, taken from a pool that is reused every
 *                     rebuild, so rebuilding each step creates no garbage
 *
 * Edge cases handled explicitly:
 *   - coincident bodies: subdivision stops at {@link #maxDepth}; bodies that
 *     still share a square are chained in that leaf (see {@link #nextInLeaf})
 *   - a body exactly on a dividing line goes to the east / south child
 *   - a body outside the root square is not inserted; it is recorded in the
 *     "outside" list so a force calculation can still account for it
 */
public final class QuadTree {
    /** Default limit on subdivision. A root 500 units wide has cells of 0.0005 units at depth 20. */
    public static final int DEFAULT_MAX_DEPTH = 20;

    public static final int NW = 0;
    public static final int NE = 1;
    public static final int SW = 2;
    public static final int SE = 3;

    /** One square of the tree. Instances are pooled and reused between rebuilds. */
    public static final class Node {
        /** Centre of the square. */
        public double cx;
        public double cy;
        /** Half of the side length. */
        public double half;
        /** 0 for the root. */
        public int depth;
        /** True once this square has been split into quadrants. */
        public boolean internal;
        /** Child squares; null where no body has ever landed. Only used when internal. */
        public Node nw;
        public Node ne;
        public Node sw;
        public Node se;
        /** For a leaf: index of its first body, or -1 if empty. Always -1 for an internal node. */
        public int body = -1;
        /** Number of bodies in this square (all descendants). */
        public int count;
        /** Total mass of those bodies. */
        public double mass;
        /** Their centre of mass. */
        public double comX;
        public double comY;

        public boolean isLeaf() {
            return !internal;
        }

        public Node child(int quadrant) {
            switch (quadrant) {
                case NW:
                    return nw;
                case NE:
                    return ne;
                case SW:
                    return sw;
                default:
                    return se;
            }
        }

        /** True if the point lies in this square (edges included). */
        public boolean contains(double x, double y) {
            return Math.abs(x - cx) <= half && Math.abs(y - cy) <= half;
        }

        /** Side length of the square. */
        public double size() {
            return half * 2;
        }
    }

    private final int maxDepth;
    private Node[] pool = new Node[256];
    private int used;
    private Node root;

    private double[] xs;
    private double[] ys;
    private double[] ms;
    /** nextInLeaf[i] = the next body sharing body i's leaf, or -1. Only max-depth leaves have chains. */
    private int[] nextInLeaf = new int[256];
    private int[] outside = new int[16];
    private int outsideCount;

    private int inserted;
    private int depthReached;
    private long subdivisions;
    private long descents;
    private int sharedLeafBodies;

    public QuadTree() {
        this(DEFAULT_MAX_DEPTH);
    }

    public QuadTree(int maxDepth) {
        this.maxDepth = Math.max(0, maxDepth);
        reset(0, 0, 1, new double[0], new double[0], new double[0]);
    }

    /**
     * Empties the tree and gives it a new root square centred on (cx, cy)
     * with the given half side. The arrays are the bodies that
     * {@link #insert} will refer to by index. Nodes go back to the pool.
     */
    public void reset(double cx, double cy, double half, double[] x, double[] y, double[] mass) {
        xs = x;
        ys = y;
        ms = mass;
        if (nextInLeaf.length < x.length) {
            nextInLeaf = new int[x.length];
        }
        used = 0;
        outsideCount = 0;
        inserted = 0;
        depthReached = 0;
        subdivisions = 0;
        descents = 0;
        sharedLeafBodies = 0;
        root = newNode(cx, cy, half, 0);
    }

    /**
     * Rebuilds the tree from the first {@code n} bodies: the root becomes the
     * smallest square that holds all of them, then each body is inserted.
     */
    public void build(double[] x, double[] y, double[] mass, int n) {
        resetToBounds(x, y, mass, n);
        for (int i = 0; i < n; i++) {
            insert(i);
        }
    }

    /**
     * Empties the tree and sizes its root to the smallest square holding the
     * first {@code n} bodies, without inserting any of them yet. O(n).
     */
    public void resetToBounds(double[] x, double[] y, double[] mass, int n) {
        double minX = 0;
        double maxX = 0;
        double minY = 0;
        double maxY = 0;
        for (int i = 0; i < n; i++) {
            if (i == 0 || x[i] < minX) {
                minX = x[i];
            }
            if (i == 0 || x[i] > maxX) {
                maxX = x[i];
            }
            if (i == 0 || y[i] < minY) {
                minY = y[i];
            }
            if (i == 0 || y[i] > maxY) {
                maxY = y[i];
            }
        }
        double half = Math.max(maxX - minX, maxY - minY) * 0.5;
        // A little slack so bodies on the extreme edge are safely inside; never a zero-size root.
        half = half * 1.0001 + 1e-9;
        reset((minX + maxX) * 0.5, (minY + maxY) * 0.5, half, x, y, mass);
    }

    /**
     * Inserts body {@code i} (an index into the arrays given to reset/build).
     * Walks down from the root, adding the body's mass to every node on the
     * way, and splits the leaf it arrives at if that leaf is already taken.
     *
     * @return false if the body lies outside the root square (it is then
     *         remembered in the outside list instead)
     */
    public boolean insert(int i) {
        double x = xs[i];
        double y = ys[i];
        if (!root.contains(x, y)) {
            if (outsideCount == outside.length) {
                outside = java.util.Arrays.copyOf(outside, outsideCount * 2);
            }
            outside[outsideCount++] = i;
            return false;
        }
        inserted++;
        Node node = root;
        while (true) {
            descents++;
            if (node.internal) {
                // Passing through: this node's aggregate now includes the new body.
                addMass(node, i);
                int q = quadrantOf(node, x, y);
                Node child = node.child(q);
                if (child == null) {
                    child = newChild(node, q);
                }
                node = child;
                continue;
            }
            if (node.count == 0) {
                // An empty leaf: the body settles here.
                node.body = i;
                nextInLeaf[i] = -1;
                addMass(node, i);
                return true;
            }
            if (node.depth >= maxDepth) {
                // Cannot split any further (coincident or extremely close bodies):
                // share the leaf by chaining the bodies together.
                nextInLeaf[i] = node.body;
                node.body = i;
                addMass(node, i);
                sharedLeafBodies++;
                return true;
            }
            // An occupied leaf: split it. Its body moves down into the matching
            // quadrant, the node becomes internal (keeping its mass totals), and
            // the loop continues to place the new body below it.
            int resident = node.body;
            node.body = -1;
            node.internal = true;
            subdivisions++;
            Node child = newChild(node, quadrantOf(node, xs[resident], ys[resident]));
            child.body = resident;
            nextInLeaf[resident] = -1;
            addMass(child, resident);
        }
    }

    /** Folds body {@code i} into a node's count, total mass and centre of mass. */
    private void addMass(Node node, int i) {
        double m = ms[i];
        double total = node.mass + m;
        if (total > 0) {
            node.comX = (node.comX * node.mass + xs[i] * m) / total;
            node.comY = (node.comY * node.mass + ys[i] * m) / total;
        } else {
            node.comX = xs[i];
            node.comY = ys[i];
        }
        node.mass = total;
        node.count++;
    }

    /** Which quadrant of {@code node} a point belongs to. Points on a dividing line go east / south. */
    public static int quadrantOf(Node node, double x, double y) {
        return (x >= node.cx ? 1 : 0) | (y >= node.cy ? 2 : 0);
    }

    private Node newChild(Node parent, int quadrant) {
        double h = parent.half * 0.5;
        double cx = parent.cx + ((quadrant & 1) != 0 ? h : -h);
        double cy = parent.cy + ((quadrant & 2) != 0 ? h : -h);
        Node child = newNode(cx, cy, h, parent.depth + 1);
        switch (quadrant) {
            case NW:
                parent.nw = child;
                break;
            case NE:
                parent.ne = child;
                break;
            case SW:
                parent.sw = child;
                break;
            default:
                parent.se = child;
                break;
        }
        if (child.depth > depthReached) {
            depthReached = child.depth;
        }
        return child;
    }

    /** Takes a node from the pool (creating one only if the pool has never been this large). */
    private Node newNode(double cx, double cy, double half, int depth) {
        if (used == pool.length) {
            pool = java.util.Arrays.copyOf(pool, used * 2);
        }
        Node n = pool[used];
        if (n == null) {
            n = new Node();
            pool[used] = n;
        }
        used++;
        n.cx = cx;
        n.cy = cy;
        n.half = half;
        n.depth = depth;
        n.internal = false;
        n.nw = null;
        n.ne = null;
        n.sw = null;
        n.se = null;
        n.body = -1;
        n.count = 0;
        n.mass = 0;
        n.comX = 0;
        n.comY = 0;
        return n;
    }

    public Node root() {
        return root;
    }

    /** Nodes in use (internal nodes plus leaves). */
    public int nodeCount() {
        return used;
    }

    /** Node number {@code k} in creation order, 0 being the root. For walking every node without recursion. */
    public Node node(int k) {
        return pool[k];
    }

    /** Depth of the deepest node (0 when the tree is only a root). */
    public int depth() {
        return depthReached;
    }

    public int maxDepth() {
        return maxDepth;
    }

    /** Bodies inserted into the tree (bodies outside the root are not counted). */
    public int bodyCount() {
        return inserted;
    }

    /** The next body sharing a leaf with body {@code i}, or -1 at the end of the chain. */
    public int nextInLeaf(int i) {
        return nextInLeaf[i];
    }

    /** Bodies that were refused because they lie outside the root square. */
    public int outsideCount() {
        return outsideCount;
    }

    public int outside(int k) {
        return outside[k];
    }

    /** Leaves that were split into four since the last reset. */
    public long subdivisions() {
        return subdivisions;
    }

    /** Node visits made by all insertions since the last reset (the work of building). */
    public long descents() {
        return descents;
    }

    /** Bodies that had to share a maximum-depth leaf with another body. */
    public int sharedLeafBodies() {
        return sharedLeafBodies;
    }
}
