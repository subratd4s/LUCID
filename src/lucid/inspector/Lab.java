package lucid.inspector;

/**
 * An algorithm that can be run one elementary operation at a time: the
 * "algorithm laboratory" level of the inspector. A lab owns a real instance
 * of the algorithm (the same class the dream itself uses), so what is stepped
 * here is the genuine code, not an animation of it.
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
