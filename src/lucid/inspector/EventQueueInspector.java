package lucid.inspector;

import java.util.ArrayList;
import java.util.List;
import lucid.structures.BinaryMinHeap;
import lucid.events.EventScheduler;
import lucid.events.WorldEvent;
import lucid.world.DreamWorld;

/**
 * Priority queue. Points at the place where the next scheduled event will
 * happen, and prints the pending events twice: in the order they will run,
 * and in the order they actually sit in the heap array - which is not sorted.
 */
public final class EventQueueInspector implements ConceptInspector {
    private final DreamWorld world;
    private boolean labOn;
    /** A private copy of the pending events; the lab pops it so the dream's own queue is untouched. */
    private BinaryMinHeap<WorldEvent> copy = new BinaryMinHeap<>();
    private final List<WorldEvent> popped = new ArrayList<>();
    private final Lab lab = new Lab() {
        @Override
        public void reset() {
            copy = new BinaryMinHeap<>();
            popped.clear();
            EventScheduler events = world.events();
            // Pushing the live array in index order reproduces the same heap layout.
            for (int i = 0; i < events.size(); i++) {
                copy.push(events.heapSlot(i));
            }
        }

        @Override
        public boolean step() {
            if (copy.isEmpty()) {
                return false;
            }
            popped.add(copy.pop()); // remove the root, move the last item up, sift it down
            return true;
        }

        @Override
        public boolean finished() {
            return copy.isEmpty();
        }

        @Override
        public long operations() {
            return popped.size();
        }

        @Override
        public String status() {
            return popped.isEmpty() ? "nothing popped yet"
                : "popped " + popped.get(popped.size() - 1).type.command() + ", " + copy.size() + " left";
        }
    };

    public EventQueueInspector(DreamWorld world) {
        this.world = world;
    }

    @Override
    public Concept concept() {
        return Concept.EVENTS;
    }

    @Override
    public void annotate(Overlay o, boolean focused) {
        WorldEvent next = world.events().peek();
        if (next == null) {
            return;
        }
        int[] at = world.eventAnchor(next);
        int x = at[0];
        int y = at[1];
        String text = focused
            ? String.format("PRIORITY QUEUE  next: %s in %.1fs", next.type.description(),
                Math.max(0, next.time - world.time()))
            : "PRIORITY QUEUE";
        o.label(Concept.EVENTS, x, y, text);
    }

    @Override
    public boolean explain(List<String> lines) {
        WorldEvent next = world.events().peek();
        if (next == null) {
            return false;
        }
        double wait = Math.max(0, next.time - world.time());
        lines.add("#PRIORITY QUEUE  ->  next event: " + next.type.description());
        lines.add(String.format("This is where the %s will happen, in %.1f s.", next.type.description(), wait));
        lines.add("It is at the root of a binary min-heap of " + world.events().size() + " events ordered by time: "
            + "every parent is due no later than its children, so the soonest event is always slot 0.");
        lines.add("Each step the dream peeks at the root, O(1). When its time comes it is popped, O(log n), "
            + "and the dream runs it.");
        lines.add(next.recurring
            ? "It is recurring: running it schedules the next one, a push that bubbles up in O(log n)."
            : "It was triggered by hand, so it runs once and is not rescheduled.");
        lines.add("~Typed events ('event ...') go through this same queue.");
        return true;
    }

    @Override
    public void describe(List<String> lines) {
        EventScheduler events = world.events();
        double now = world.time();
        if (labOn) {
            describeLab(lines, now);
            return;
        }
        lines.add("#PRIORITY QUEUE INSPECTOR");
        lines.add(String.format("Simulation time  %.1fs", now));
        lines.add("Pending events   " + events.size());
        lines.add("Executed so far  " + events.executed());
        lines.add("");
        lines.add("#Order of execution (sorted copy)");
        List<WorldEvent> upcoming = events.upcoming();
        for (int i = 0; i < upcoming.size() && i < 6; i++) {
            WorldEvent e = upcoming.get(i);
            lines.add(String.format("%d. in %5.1fs  %s", i + 1, Math.max(0, e.time - now), e.type.description()));
        }
        lines.add("");
        lines.add("#Heap array (a heap is not sorted)");
        for (int i = 0; i < events.size() && i < 6; i++) {
            WorldEvent e = events.heapSlot(i);
            String parent = i == 0 ? "root" : "parent [" + (i - 1) / 2 + "]";
            lines.add(String.format("[%d] t=%6.1f %-7s %s", i, e.time, e.type.command(), parent));
        }
        lines.add("");
        int shown = 0;
        for (String entry : world.recentEvents()) {
            if (shown++ == 0) {
                lines.add("#Recently executed");
            }
            if (shown > 3) {
                break;
            }
            lines.add("~" + entry);
        }
        lines.add("~peek O(1)   push / pop O(log n)");
    }

    /** The laboratory view: the copied heap array after each pop, and what came out. */
    private void describeLab(List<String> lines, double now) {
        lines.add("#PRIORITY QUEUE LAB  (a copy)");
        lines.add("Each step is one pop(): take the root,");
        lines.add("move the last item up, sift it down.");
        lines.add("");
        lines.add("#Heap array now");
        if (copy.isEmpty()) {
            lines.add("~(empty)");
        }
        for (int i = 0; i < copy.size() && i < 7; i++) {
            WorldEvent e = copy.get(i);
            String parent = i == 0 ? "root" : "parent [" + (i - 1) / 2 + "]";
            lines.add(String.format("[%d] t=%6.1f %-7s %s", i, e.time, e.type.command(), parent));
        }
        lines.add("");
        lines.add("#Popped, in order");
        int from = Math.max(0, popped.size() - 6);
        for (int i = from; i < popped.size(); i++) {
            WorldEvent e = popped.get(i);
            lines.add(String.format("%d. t=%6.1f  %s", i + 1, e.time, e.type.description()));
        }
        lines.add("~Times come out ascending although");
        lines.add("~the array was never sorted.");
    }

    @Override
    public Lab lab() {
        return lab;
    }

    @Override
    public void labMode(boolean on) {
        labOn = on;
    }
}
