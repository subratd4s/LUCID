package lucid.inspector;

/**
 * An algorithm that can be run one elementary operation at a time: the
 * "algorithm laboratory" level of the inspector. Most labs own their own
 * instance of the class the dream uses (BFS, DFS, flood fill, quadtree, the
 * event heap, the graph search) and step that code. The two recursion labs
 * replay what the recursion actually did: the forest replays the recorded
 * calls of RecursiveTree.grow, the sky steps through the finished levels of
 * midpoint displacement. A lab never changes the dream.
 */
public interface Lab {
    /** Starts the algorithm again from the beginning, on the current state of the dream. */
    void reset();

    /**
     * Performs one elementary operation (visit one cell, expand one node...).
     *
     * @return false if the algorithm had already finished
     */
    boolean step();

    boolean finished();

    /** Elementary operations performed since the last reset. */
    long operations();

    /** One line describing where the algorithm is now. */
    String status();
}
