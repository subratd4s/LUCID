package lucid.inspector;

import java.util.List;
import lucid.particles.Particle;
import lucid.particles.ParticleSystem;
import lucid.particles.ParticleType;
import lucid.rendering.Palette;
import lucid.structures.ParticleList;
import lucid.world.DreamWorld;

/**
 * Linked list. Numbers the first nodes of the real particle list on screen,
 * draws the links between them in list order, and prints the chain.
 */
public final class ParticleListInspector implements ConceptInspector {
    private static final int SHOWN = 6;
    private final DreamWorld world;

    public ParticleListInspector(DreamWorld world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.PARTICLES;
    }

    private boolean onScreen(Particle p) {
        return p.x >= 0 && p.x < world.width() && p.y >= 0 && p.y < world.height();
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        ParticleList list = world.particles().list;
        // The label points at the first node that is actually visible as a mote of light.
        for (ParticleList.Node n = list.head(); n != null; n = n.next) {
            Particle p = n.particle;
            if (p.type != ParticleType.FOG && p.glyph != ' ' && p.brightness > 0.2 && onScreen(p)) {
                String text = focused ? "LINKED LIST  " + p.label() + " " + p.type : "LINKED LIST";
                o.label(Concept.PARTICLES, (int) p.x, (int) p.y, text);
                break;
            }
        }
        if (!focused) {
            return;
        }
        // Follow node.next from the head and connect consecutive nodes.
        Particle previous = null;
        int index = 0;
        for (ParticleList.Node n = list.head(); n != null && index < SHOWN; n = n.next) {
            Particle p = n.particle;
            if (!onScreen(p)) {
                continue;
            }
            if (previous != null) {
                o.link((int) previous.x, (int) previous.y, (int) p.x, (int) p.y, '·', Palette.UI_LINK);
            }
            previous = p;
            index++;
        }
        index = 0;
        for (ParticleList.Node n = list.head(); n != null && index < SHOWN; n = n.next) {
            Particle p = n.particle;
            if (!onScreen(p)) {
                continue;
            }
            index++;
            o.text((int) p.x, (int) p.y, String.valueOf(index), Palette.UI_BG, Palette.UI_ACCENT);
        }
    }

    @Override
    public boolean explain(List<String> lines) {
        ParticleList list = world.particles().list;
        int index = 0;
        ParticleList.Node node = null;
        for (ParticleList.Node n = list.head(); n != null; n = n.next, index++) {
            Particle p = n.particle;
            if (p.type != ParticleType.FOG && p.glyph != ' ' && p.brightness > 0.2 && onScreen(p)) {
                node = n;
                break;
            }
        }
        if (node == null) {
            return false;
        }
        Particle p = node.particle;
        lines.add("#LINKED LIST  ->  " + p.label() + " (" + p.type.toString().toLowerCase().replace('_', ' ') + ")");
        lines.add("This mote is node " + (index + 1) + " of " + list.size() + ". Its node holds the particle and a "
            + "next pointer to " + (node.next == null ? "nothing: it is the tail" : node.next.particle.label()) + ".");
        lines.add(String.format("Why it moves: every step the system walks the list from the head and, for this "
            + "node, %s Velocity now (%+.1f, %+.1f).", motion(p.type), p.vx, p.vy));
        lines.add(String.format("It has lived %.1f of %.1f s. When its age passes its life, the walk unlinks it "
            + "in O(1) (prev.next = node.next) and its node goes to a free list for reuse.", p.age, p.life));
        return true;
    }

    /** What ParticleSystem.move does to one particle of this type, in words. */
    private static String motion(ParticleType type) {
        switch (type) {
            case STARDUST:
                return "adds its velocity plus a little wind and a slow sideways sway, and twinkles its brightness.";
            case DUST:
                return "drifts it with the wind and a gentle vertical wave.";
            case FIREFLY:
                return "steers its heading with two slow sine waves, damps it, moves it, and blinks it.";
            case METEOR:
                return "moves it in a straight line and drops a trail particle behind it.";
            case METEOR_TRAIL:
                return "leaves it in place and fades it out.";
            case FOG:
                return "drifts it with the wind and fades it in and out.";
            case PORTAL_SPARK:
                return "rotates its velocity a little so it spirals outward from the portal.";
            case EMBER:
                return "moves it by its velocity and fades it as it ages.";
            case FREE:
                return "moves it by its velocity; the dream itself steers that velocity each step (attraction, "
                    + "separation, or swirling around the hole).";
            default:
                return "updates it.";
        }
    }

    @Override
    public void describe(List<String> lines) {
        ParticleSystem ps = world.particles();
        ParticleList list = ps.list;
        lines.add("#LINKED LIST INSPECTOR");
        lines.add("head");
        lines.add(" │");
        lines.add(" ▼");
        int shown = 0;
        for (ParticleList.Node n = list.head(); n != null && shown < SHOWN; n = n.next) {
            Particle p = n.particle;
            lines.add(String.format("[%s %-12s] →  (%3.0f,%3.0f)", p.label(), p.type, p.x, p.y));
            shown++;
        }
        int rest = list.size() - shown;
        if (rest > 0) {
            lines.add("~ … " + rest + " more nodes …");
        }
        ParticleList.Node tail = list.tail();
        lines.add((tail == null ? "" : "[" + tail.particle.label() + "] ") + "→ null     (tail)");
        lines.add("");
        lines.add("Active nodes    " + list.size() + " / " + ps.capacity());
        lines.add("Insertions      " + list.insertions());
        lines.add("Removals        " + list.removals());
        lines.add("Free-list nodes " + list.freeNodes() + "  (recycled)");
        StringBuilder kinds = new StringBuilder("~");
        for (ParticleType t : ParticleType.values()) {
            if (ps.count(t) > 0) {
                kinds.append(t.name().toLowerCase().replace("_", " ")).append(' ').append(ps.count(t)).append("  ");
            }
        }
        lines.add(kinds.toString().trim());
        lines.add("~Insert at tail O(1). Remove during");
        lines.add("~traversal O(1): re-point one link.");
    }
}
