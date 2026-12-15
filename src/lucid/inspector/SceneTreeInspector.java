package lucid.inspector;

import java.util.ArrayList;
import java.util.List;
import lucid.rendering.Sprite;
import lucid.structures.SceneNode;
import lucid.world.ForgottenSky;

/**
 * Scene tree. Walks the temple island's real hierarchy in pre-order, one node
 * at a time, lighting up the visited node together with its whole subtree.
 */
public final class SceneTreeInspector implements ConceptInspector {
    private static final int SUBTREE_BG = 0x3B2C82;
    private final ForgottenSky world;
    private final List<SceneNode> order = new ArrayList<>();
    private final List<Integer> depths = new ArrayList<>();

    public SceneTreeInspector(ForgottenSky world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.TREE;
    }

    /** Rebuilds the pre-order visiting sequence by actually traversing the tree. */
    private SceneNode cursor() {
        order.clear();
        depths.clear();
        world.heroIsland.traverse((node, wx, wy, depth) -> {
            order.add(node);
            depths.add(depth);
        });
        // traverse() from a subtree computes positions relative to it; restore world positions.
        world.sceneRoot.traverse((node, wx, wy, depth) -> { });
        return order.get((int) (world.time() * 1.1) % order.size());
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        SceneNode cursor = cursor();
        int[] b = world.heroIsland.bounds();
        o.label(Concept.TREE, (b[0] + b[2]) / 2, b[1], focused ? "SCENE TREE  visiting: " + cursor.name : "SCENE TREE");
        if (!focused) {
            return;
        }
        highlightSubtree(o, cursor);
    }

    /** Recursion over children: a node's highlight includes everything beneath it. */
    private void highlightSubtree(Overlay o, SceneNode node) {
        Sprite s = node.sprite;
        if (s != null) {
            for (int i = 0; i < s.count; i++) {
                o.highlight(node.worldX + s.dx[i], node.worldY + s.dy[i], SUBTREE_BG);
            }
        }
        for (SceneNode child : node.children) {
            highlightSubtree(o, child);
        }
    }

    @Override
    public boolean explain(List<String> lines) {
        SceneNode island = world.heroIsland;
        SceneNode cursor = cursor();
        int children = island.children.size();
        lines.add("#SCENE TREE  ->  " + island.name);
        lines.add("This island is one node of an n-ary tree. It owns " + children + " child nodes and "
            + (island.count() - 1) + " descendants in all (temple, columns, chains, lamps), " + island.height()
            + " levels deep.");
        lines.add("Each node stores its position relative to its parent; its screen position is parent + offset, "
            + "computed by a pre-order traversal every frame.");
        lines.add("Why it moves: the island bobs. One assignment changes the island's y (now row " + island.worldY
            + ") and the traversal carries it to every descendant, so the whole temple rises and sinks with it.");
        lines.add("~Traversal is visiting \"" + cursor.name + "\" now (the shaded subtree).");
        return true;
    }

    @Override
    public void describe(List<String> lines) {
        SceneNode cursor = cursor();
        SceneNode root = world.heroIsland;
        lines.add("#SCENE TREE INSPECTOR");
        int limit = Math.max(6, world.height - 15); // leave room for the figures below
        for (int i = 0; i < order.size() && i < limit; i++) {
            SceneNode n = order.get(i);
            StringBuilder sb = new StringBuilder();
            sb.append(n == cursor ? "#▸ " : "  ");
            for (int d = 0; d < depths.get(i); d++) {
                sb.append("  ");
            }
            sb.append(n.name);
            if (!n.children.isEmpty()) {
                sb.append("  (").append(n.children.size()).append(")");
            }
            lines.add(sb.toString());
        }
        if (order.size() > limit) {
            lines.add("~  … " + (order.size() - limit) + " more nodes");
        }
        lines.add("");
        lines.add("Nodes in subtree " + root.count() + "   height " + root.height());
        lines.add("Whole world      " + world.sceneRoot.count() + " nodes, "
            + world.islands.size() + " islands");
        lines.add("Visiting         " + cursor.name + " (depth " + cursor.depth() + ")");
        lines.add("Local position   (" + cursor.x + ", " + cursor.y + ")");
        lines.add("World position   (" + cursor.worldX + ", " + cursor.worldY + ")");
        lines.add("~Pre-order DFS, recursive: O(n) time,");
        lines.add("~O(height) stack. Child = parent + local.");
    }
}
