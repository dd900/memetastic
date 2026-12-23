package net.gsantner.memetastic.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class CaptionEditorTest {
    @Test public void classicAddsTwoAndDuplicateIsIndependent() {
        CaptionDocument doc = new CaptionDocument();
        assertTrue(doc.boxes().isEmpty());
        doc.add("one");
        doc.selected().text = "panel";
        doc.selected().color = 23;
        doc.classic("two");
        assertEquals(3, doc.boxes().size());
        assertTrue(doc.boxes().get(1).y < doc.boxes().get(2).y);
        doc.select(0);
        doc.duplicate();
        assertEquals("panel", doc.selected().text);
        assertEquals(23, doc.selected().color);
        assertNotEquals(doc.boxes().get(0).y, doc.selected().y, 0.001f);
        doc.selected().text = "different";
        assertEquals("panel", doc.boxes().get(0).text);
        doc.delete();
        doc.undo();
        assertEquals("different", doc.selected().text);
        doc.redo();
        assertEquals(3, doc.boxes().size());
        doc.undo();
        doc.add("three");
        assertFalse(doc.canRedo());
    }

    @Test public void oneGestureIsOneUndoAndLastBoxCanBeDeleted() {
        CaptionDocument doc = new CaptionDocument();
        doc.add("font");
        doc.checkpoint();
        for (int i = 1; i <= 30; i++) doc.selected().x = i / 100f;
        doc.undo();
        assertEquals(.5f, doc.selected().x, .001f);
        doc.redo();
        assertEquals(.3f, doc.selected().x, .001f);
        doc.delete();
        assertNull(doc.selected());
        doc.undo();
        assertEquals("font", doc.selected().font);
    }
}
