package lucid.structures;

import java.util.ArrayList;
import java.util.List;
import lucid.rendering.Sprite;

/**
 * A node in the scene tree (a general n-ary tree).
 *
 * Every piece of floating architecture is a node: an island owns its rock,
 * its temple, its chains; the temple owns its columns and pediment. A node's
 * position is stored relative to its parent, so moving an island (the gentle
 * bobbing) moves everything standing on it with a single assignment.
 *
 *   world
 *   └── island
 *       ├── rock
 *       ├── temple
 *       │   ├── column[0]
 *       │   ├── column[1]
 *       │   └── pediment
 *       └── chain[0]
 */
public final class SceneNode {

    /** Callback for {@link #traverse}. */
    public interface Visitor {
        void visit(SceneNode node, int worldX, int worldY, int depth);
    }

    public final String name;
    public final String kind;
    /** Position relative to the parent, in cells. */
    public int x;
    public int y;
    /** May be null for pure grouping nodes. */
    public Sprite sprite;
    public SceneNode parent;
    public final List<SceneNode> children = new ArrayList<>();

    /** Absolute position, refreshed on every traversal. */
    public int worldX;
    public int worldY;

    public SceneNode(String name, String kind) {
        this.name = name;
        this.kind = kind;
    }

    public SceneNode(String name, String kind, int x, int y, Sprite sprite) {
        this.name = name;
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.sprite = sprite;
    }

    public SceneNode add(SceneNode child) {
        child.parent = this;
        children.add(child);
        return child;
    }

    /**
     * Pre-order depth-first traversal. Each recursive call passes the
     * accumulated parent position down, turning local coordinates into world
     * coordinates on the way. O(n) time, O(height) stack.
     */
    public void traverse(Visitor visitor) {
        traverse(visitor, 0, 0, 0);
    }

    private void traverse(Visitor visitor, int parentX, int parentY, int depth) {
        worldX = parentX + x;
        worldY = parentY + y;
        visitor.visit(this, worldX, worldY, depth);
        for (int i = 0; i < children.size(); i++) {
            children.get(i).traverse(visitor, worldX, worldY, depth + 1);
        }
    }

    /** Number of nodes in this subtree, counted recursively. */
    public int count() {
        int n = 1;
        for (SceneNode c : children) {
            n += c.count();
        }
        return n;
    }

    /** Height of this subtree: 0 for a leaf. */
    public int height() {
        int h = -1;
        for (SceneNode c : children) {
            h = Math.max(h, c.height());
        }
        return h + 1;
    }

    /** Distance from the root. */
    public int depth() {
        int d = 0;
        for (SceneNode p = parent; p != null; p = p.parent) {
            d++;
        }
        return d;
    }

    /** Depth-first search for the first node with the given kind, or null. */
    public SceneNode findKind(String wanted) {
        if (kind.equals(wanted)) {
            return this;
        }
        for (SceneNode c : children) {
            SceneNode hit = c.findKind(wanted);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /**
     * World-space bounding box of this subtree as {minX, minY, maxX, maxY}.
     * Call after a traversal so world positions are current.
     */
    public int[] bounds() {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        int baseX = worldX - x;
        int baseY = worldY - y;
        traverse((node, wx, wy, depth) -> {
            if (node.sprite != null && !node.sprite.isEmpty()) {
                b[0] = Math.min(b[0], wx + node.sprite.minX);
                b[1] = Math.min(b[1], wy + node.sprite.minY);
                b[2] = Math.max(b[2], wx + node.sprite.maxX);
                b[3] = Math.max(b[3], wy + node.sprite.maxY);
            }
        }, baseX, baseY, 0);
        return b;
    }

    @Override
    public String toString() {
        return name;
    }
}
