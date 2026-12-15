package lucid.entities;

/**
 * The moon, described geometrically: a lit disc with a second "shadow" disc
 * subtracted from it. A shadow offset of zero gives a full moon; a larger
 * offset leaves a crescent. Coordinates are in cells; the radius is in rows.
 */
public final class Moon {
    public final double centerX;
    public final double centerY;
    public final double radius;
    /** Horizontal offset of the shadow disc as a fraction of the radius; 0 = full moon. */
    public final double shadowOffset;

    public Moon(double centerX, double centerY, double radius, double shadowOffset) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.radius = radius;
        this.shadowOffset = shadowOffset;
    }

    public boolean isFull() {
        return shadowOffset == 0;
    }

    /**
     * Is the point lit? {@code dx} is measured in row units (already divided
     * by the cell aspect ratio) so the disc is round on screen.
     */
    public boolean lit(double dx, double dy) {
        if (dx * dx + dy * dy > radius * radius) {
            return false;
        }
        if (shadowOffset == 0) {
            return true;
        }
        double sx = dx - shadowOffset * radius;
        double sr = radius * 0.96;
        return sx * sx + dy * dy > sr * sr;
    }
}
