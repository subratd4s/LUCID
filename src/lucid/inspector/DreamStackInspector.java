package lucid.inspector;

import java.util.List;
import lucid.structures.IntStack;
import lucid.universe.Universe;
import lucid.world.Gate;
import lucid.world.Worlds;

/**
 * Stack. Shows the dream history exactly as it is stored: the dreams left
 * behind, most recent on top. "portal enter" pushes; "dream back" pops.
 */
public final class DreamStackInspector implements ConceptInspector {
    private final Universe universe;

    public DreamStackInspector(Universe universe) {
        this.universe = universe;
    }

    @Override
    public Concept concept() {
        return Concept.STACK;
    }

    @Override
    public boolean overview() {
        return false;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        IntStack history = universe.history;
        // Point at the portal that leads back to the dream on top of the stack, if there is one.
        Gate back = null;
        if (!history.isEmpty()) {
            back = universe.gateTo(universe.graph.id(history.peek()));
        }
        List<Gate> gates = universe.current().gates();
        if (back == null && !gates.isEmpty()) {
            back = gates.get(0);
        }
        if (back == null) {
            return;
        }
        String text = !focused ? "DREAM STACK"
            : history.isEmpty() ? "DREAM STACK  empty"
            : "DREAM STACK  top: " + Worlds.title(universe.graph.id(history.peek()));
        o.label(Concept.STACK, (int) Math.round(back.x), (int) Math.round(back.y) + 1, text);
    }

    @Override
    public boolean explain(List<String> lines) {
        IntStack history = universe.history;
        lines.add("#DREAM STACK  ->  the way back");
        if (history.isEmpty()) {
            lines.add("The history stack is empty: this is the dream you started in, so 'dream back' has nowhere "
                + "to go.");
            lines.add("Entering a portal will push " + Worlds.title(universe.currentId()) + " onto it.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < history.size(); i++) {
                sb.append(i == 0 ? "" : " | ").append(Worlds.shortName(universe.graph.id(history.get(i))));
            }
            String top = Worlds.title(universe.graph.id(history.peek()));
            lines.add("Stack, bottom to top: " + sb + "  (" + history.size() + " entr"
                + (history.size() == 1 ? "y" : "ies") + ").");
            lines.add("This portal leads back to the top entry, " + top + ". 'dream back' pops it in O(1) and "
                + "travels there.");
            lines.add("That dream was not updated while it waited on the stack, so it resumes exactly where you "
                + "left it.");
        }
        lines.add("~Last in, first out: you go back in the reverse order you came.");
        return true;
    }

    @Override
    public void describe(List<String> lines) {
        IntStack history = universe.history;
        lines.add("#DREAM STACK INSPECTOR");
        lines.add("Now dreaming   " + Worlds.title(universe.currentId()));
        lines.add("Stack size     " + history.size() + "   (deepest " + history.deepest() + ")");
        lines.add("Pushes so far  " + history.pushes());
        lines.add("");
        if (history.isEmpty()) {
            lines.add("  ┌──────────────────────────┐");
            lines.add("  │         (empty)          │");
            lines.add("  └──────────────────────────┘");
        } else {
            lines.add("  ┌──────────────────────────┐");
            int shown = 0;
            for (int i = history.size() - 1; i >= 0 && shown < 6; i--, shown++) {
                String name = Worlds.title(universe.graph.id(history.get(i)));
                lines.add((i == history.size() - 1 ? "#" : "") + String.format("  │ [%d] %-20s │%s", i, name,
                    i == history.size() - 1 ? " ← top" : ""));
            }
            if (history.size() > shown) {
                lines.add("  │ … " + (history.size() - shown) + " more below           │");
            }
            lines.add("  └──────────────────────────┘");
        }
        lines.add("");
        lines.add("portal enter   push(current dream)");
        lines.add("dream back     current = pop()");
        lines.add("~A dream on the stack is paused, not");
        lines.add("~discarded: it resumes as it was left.");
        lines.add("~push / pop / peek are O(1).");
    }
}
