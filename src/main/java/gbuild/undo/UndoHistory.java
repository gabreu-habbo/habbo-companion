package gbuild.undo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/** The last {@link #MAX} real actions, newest first. Not thread-safe: the owner locks. */
public final class UndoHistory {

    public static final int MAX = 10;
    private final Deque<UndoEntry> entries = new ArrayDeque<>();

    public void push(UndoEntry e) {
        entries.addFirst(e);
        while (entries.size() > MAX) entries.removeLast();
    }

    public Optional<UndoEntry> pop() {
        return Optional.ofNullable(entries.pollFirst());
    }

    public int size() { return entries.size(); }

    public void clear() { entries.clear(); }
}
