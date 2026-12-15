package lucid.math;

/**
 * Mutable 2D vector. Mutable on purpose: the simulation reuses instances every
 * step instead of allocating new ones, which keeps the frame loop garbage-free.
 */
public final class Vec2 {
    public double x;
    public double y;

    public Vec2() {
    }

    public Vec2(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public Vec2 set(double x, double y) {
        this.x = x;
        this.y = y;
        return this;
    }

    public Vec2 set(Vec2 o) {
        this.x = o.x;
        this.y = o.y;
        return this;
    }

    public Vec2 add(Vec2 o) {
        x += o.x;
        y += o.y;
        return this;
    }

    public Vec2 add(double dx, double dy) {
        x += dx;
        y += dy;
        return this;
    }

    /** Adds {@code o * s} without allocating. */
    public Vec2 addScaled(Vec2 o, double s) {
        x += o.x * s;
        y += o.y * s;
        return this;
    }

    public Vec2 sub(Vec2 o) {
        x -= o.x;
        y -= o.y;
        return this;
    }

    public Vec2 scale(double s) {
        x *= s;
        y *= s;
        return this;
    }

    public double lengthSq() {
        return x * x + y * y;
    }

    public double length() {
        return Math.sqrt(x * x + y * y);
    }

    /** Scales to unit length. A zero vector stays zero. */
    public Vec2 normalize() {
        double l = length();
        if (l > 1e-9) {
            x /= l;
            y /= l;
        }
        return this;
    }

    /** Clamps the magnitude to at most {@code max}. */
    public Vec2 limit(double max) {
        double l2 = lengthSq();
        if (l2 > max * max) {
            double s = max / Math.sqrt(l2);
            x *= s;
            y *= s;
        }
        return this;
    }

    public Vec2 setMagnitude(double m) {
        normalize();
        return scale(m);
    }

    public static double distance(double ax, double ay, double bx, double by) {
        double dx = ax - bx;
        double dy = ay - by;
        return Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public String toString() {
        return String.format("(%.2f, %.2f)", x, y);
    }
}
