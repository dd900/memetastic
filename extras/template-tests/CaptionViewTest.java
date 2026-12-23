package net.gsantner.memetastic.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import net.gsantner.memetastic.data.CaptionDocument;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 29)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CaptionViewTest {
    private final CaptionDocument doc = new CaptionDocument();
    private CaptionView view;
    private Bitmap image;
    private boolean edit;

    @Before public void setup() {
        image = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888);
        image.eraseColor(0xff333333);
        view = new CaptionView(RuntimeEnvironment.getApplication(), null);
        view.bind(doc, editing -> edit = editing);
        view.setImageBitmap(image);
        int size = View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY);
        view.measure(size, size);
        view.layout(0, 0, 600, 600);
        doc.add("missing-font");
        draw();
    }

    private void draw() {
        view.draw(new Canvas(Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)));
    }

    private void touch(int action, int x, int y) {
        MotionEvent event = MotionEvent.obtain(10, 25, action, x, y, 0);
        view.onTouchEvent(event);
        event.recycle();
    }

    @Test public void slightVerticalJitterOnWideImageIsStillATap() {
        int jitter = android.view.ViewConfiguration.get(view.getContext()).getScaledTouchSlop() - 1;
        touch(0, 300, 300);
        touch(2, 300, 300 + jitter);
        touch(1, 300, 300 + jitter);
        assertTrue(edit);
        assertEquals(.5f, doc.selected().y, 0f);
    }

    @Test public void dragMapsLetterboxedImageAndTapEdits() {
        doc.selected().text = "A";
        draw();
        touch(0, 300, 300);
        touch(2, 370, 340);
        touch(2, 450, 375);
        touch(1, 450, 375);
        assertEquals(.75f, doc.selected().x, .01f);
        assertEquals(.75f, doc.selected().y, .01f);
        assertFalse(edit);
        draw();
        touch(0, 450, 375);
        touch(1, 450, 375);
        assertTrue(edit);
        doc.undo();
        assertEquals(.5f, doc.selected().x, .001f);
        touch(0, 20, 180);
        touch(1, 20, 180);
        assertNull(doc.selected());
    }

    @Test public void exportSkipsEmptyAndKeepsIndependentFormatting() {
        assertTrue(image.sameAs(view.export()));
        assertEquals("", doc.selected().text);
        doc.classic("none");
        doc.select(2);
        doc.selected().text = "Text";
        doc.selected().color = 0xffff0000;
        assertTrue(doc.hasText());
        assertFalse(image.sameAs(view.export()));
        assertEquals(0xffffffff, doc.boxes().get(1).color);
        assertEquals("Text", doc.selected().text);
    }

    @Test public void twistAndPinch() {
        doc.selected().text = "WIDE TEXT";
        draw();
        Bitmap before = view.export();
        touch(0, 300, 300);
        two(MotionEvent.ACTION_POINTER_DOWN | 256, 80);
        two(MotionEvent.ACTION_MOVE, -80);
        assertEquals(90, doc.selected().rotation);
        assertFalse(before.sameAs(view.export()));
        two(MotionEvent.ACTION_MOVE, -120);
        two(MotionEvent.ACTION_POINTER_UP | 256, -120);
        touch(1, 300, 300);
        draw();
        // Pick a painted point beyond the unrotated line, independent of the active font.
        Bitmap rotated = view.export();
        int y = 399;
        while (y > 250 && rotated.getPixel(400, y) == image.getPixel(400, y)) y--;
        assertTrue(y > 250);
        int tapY = 150 + Math.round(y * .75f);
        touch(0, 300, tapY);
        touch(1, 300, tapY);
        assertTrue(edit);
        assertEquals(21, doc.selected().size);
        doc.undo();
        assertTrue(before.sameAs(view.export()));
    }

    @Test public void pinchIsOneUndo() {
        touch(0, 300, 300);
        two(MotionEvent.ACTION_POINTER_DOWN | 256, 80);
        two(MotionEvent.ACTION_MOVE, 100);
        two(MotionEvent.ACTION_MOVE, 120);
        two(MotionEvent.ACTION_POINTER_UP | 256, 120);
        touch(1, 300, 300);
        assertEquals(21, doc.selected().size);
        doc.undo();
        assertEquals(14, doc.selected().size);
    }

    private void two(int action, int span) {
        MotionEvent.PointerCoords a = new MotionEvent.PointerCoords(), b = new MotionEvent.PointerCoords();
        a.x = a.y = b.y = 300;
        b.x = 300 + Math.max(0, span);
        b.y = 300 - Math.min(0, span);
        MotionEvent event = MotionEvent.obtain(10, 30, action, 2, new int[]{0, 1},
                new MotionEvent.PointerCoords[]{a, b}, 0, 1, 1, 0, 0, 0, 0);
        view.onTouchEvent(event);
        event.recycle();
    }
}
