package net.gsantner.memetastic.data;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class CaptionDocument implements Serializable {
    public static final class Box implements Serializable {
        public String text = "", font;
        public float x = .5f, y;
        public int size = MemeLibConfig.FONT_SIZES.DEFAULT;
        public int color = MemeLibConfig.MEME_COLORS.DEFAULT_TEXT;
        public int outline = MemeLibConfig.MEME_COLORS.DEFAULT_BORDER;
        public boolean caps = true;

        Box(String font, float y) {
            this.font = font;
            this.y = y;
        }

        Box(Box source) {
            this(source.font, source.y);
            x = source.x;
            text = source.text;
            size = source.size;
            color = source.color;
            outline = source.outline;
            caps = source.caps;
        }
    }

    private static final class State implements Serializable {
        final List<Box> boxes = new ArrayList<>();
        int selected = -1;
    }

    private State state = new State();
    // Do not put the whole undo history in Android's saved-state transaction.
    private transient ArrayDeque<State> past, future;

    public List<Box> boxes() { return state.boxes; }
    public void select(int index) { state.selected = index; }
    public Box selected() { return state.selected < 0 ? null : boxes().get(state.selected); }
    public boolean canUndo() { return past != null && !past.isEmpty(); }
    public boolean canRedo() { return future != null && !future.isEmpty(); }

    public void checkpoint() {
        if (past == null) {
            past = new ArrayDeque<>();
            future = new ArrayDeque<>();
        }
        State copy = new State();
        copy.selected = state.selected;
        for (Box box : boxes()) copy.boxes.add(new Box(box));
        past.push(copy);
        if (past.size() > 50) past.removeLast();
        future.clear();
    }

    public void undo() {
        if (canUndo()) {
            future.push(state);
            state = past.pop();
        }
    }

    public void redo() {
        if (canRedo()) {
            past.push(state);
            state = future.pop();
        }
    }

    public void add(String font) {
        checkpoint();
        select(boxes().size());
        boxes().add(new Box(font, .5f));
    }

    public void classic(String font) {
        checkpoint();
        select(boxes().size());
        boxes().add(new Box(font, .1f));
        boxes().add(new Box(font, .9f));
    }

    public void duplicate() {
        if (selected() == null) return;
        checkpoint();
        Box copy = new Box(selected());
        copy.y += copy.y > .75f ? -.15f : .15f;
        select(boxes().size());
        boxes().add(copy);
    }

    public void delete() {
        if (selected() == null) return;
        checkpoint();
        boxes().remove(state.selected);
        select(-1);
    }

    public boolean hasText() {
        for (Box box : boxes()) if (!box.text.trim().isEmpty()) return true;
        return false;
    }
}
