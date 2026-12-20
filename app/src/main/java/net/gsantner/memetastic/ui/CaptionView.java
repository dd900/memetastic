package net.gsantner.memetastic.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.support.v7.widget.AppCompatImageView;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import net.gsantner.memetastic.data.CaptionDocument;
import net.gsantner.memetastic.data.CaptionDocument.Box;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.data.MemeLibConfig.FONT_SIZES;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

import io.github.gsantner.memetastic.R;

public class CaptionView extends AppCompatImageView {
    public interface Listener { void selectionChanged(boolean edit); }
    private CaptionDocument document;
    private Listener listener;
    private final ArrayList<RectF> bounds = new ArrayList<>();
    private final Matrix inverse = new Matrix();
    private final float[] point = new float[2];
    private final int slop;
    private int hit, initialSize;
    private float downX, downY, touchX, touchY, startX, startY, span;
    private boolean changed, pinching;

    public CaptionView(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void bind(CaptionDocument document, Listener listener) {
        this.document = document;
        this.listener = listener;
    }

    private Bitmap image() { return ((BitmapDrawable) getDrawable()).getBitmap(); }

    public Bitmap export() {
        Bitmap result = image().copy(Bitmap.Config.ARGB_8888, true);
        drawBoxes(new Canvas(result), false);
        return result;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (document == null || getDrawable() == null) return;
        canvas.save();
        canvas.translate(getPaddingLeft(), getPaddingTop());
        canvas.concat(getImageMatrix());
        Rect rect = getDrawable().getBounds();
        canvas.scale((float) rect.width() / image().getWidth(), (float) rect.height() / image().getHeight());
        canvas.clipRect(0, 0, image().getWidth(), image().getHeight());
        drawBoxes(canvas, true);
        canvas.restore();
    }

    private void drawBoxes(Canvas canvas, boolean preview) {
        int width = image().getWidth(), height = image().getHeight();
        float unit = Math.min(width, height) / 133f;
        if (preview) bounds.clear();
        for (Box box : document.boxes()) {
            boolean empty = box.text.trim().isEmpty();
            if (empty && !preview) continue;
            String text = empty ? getResources().getString(R.string.add_text)
                    : box.caps ? box.text.toUpperCase(Locale.getDefault()) : box.text;
            TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            MemeData.Font font = MemeData.findFont(new File(box.font));
            if (font != null) paint.setTypeface(font.typeFace);
            paint.setTextSize(Math.max(1, unit * (empty ? Math.min(box.size, 9) : box.size)));
            float edge = Math.max(.5f, paint.getTextSize() / 14f);
            int wrap = Math.max(1, (int) (width - 4 * edge));
            StaticLayout layout = new StaticLayout(text, paint, wrap, Layout.Alignment.ALIGN_CENTER, 1, 0, true);
            float longest = 0;
            for (int line = 0; line < layout.getLineCount(); line++) longest = Math.max(longest, layout.getLineWidth(line));
            float halfW = Math.min(width / 2f, longest / 2 + edge * 2);
            float halfH = Math.min(height / 2f, layout.getHeight() / 2f + edge);
            float cx = clamp(box.x * width, halfW, width - halfW);
            float cy = clamp(box.y * height, halfH, height - halfH);
            canvas.save();
            canvas.translate(cx - wrap / 2f, cy - layout.getHeight() / 2f);
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            paint.setStrokeWidth(edge * 2);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(empty ? Color.BLACK : box.outline);
            layout.draw(canvas);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(empty ? Color.WHITE : box.color);
            layout.draw(canvas);
            canvas.restore();
            if (preview) {
                RectF rect = new RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
                bounds.add(rect);
                if (box == document.selected() || empty) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(.5f, unit * .7f));
                    paint.setColor(box == document.selected() ? 0xff00c6ff : 0x99ffffff);
                    canvas.drawRect(rect, paint);
                }
            }
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(value, max));
    }

    private float distance(MotionEvent event) {
        return (float) Math.hypot(event.getX(1) - event.getX(), event.getY(1) - event.getY());
    }

    private void beginChange() {
        if (!changed) document.checkpoint();
        changed = true;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (document == null || getDrawable() == null || !getImageMatrix().invert(inverse)) return false;
        Rect rect = getDrawable().getBounds();
        if (rect.isEmpty()) return false;
        point[0] = event.getX() - getPaddingLeft();
        point[1] = event.getY() - getPaddingTop();
        inverse.mapPoints(point);
        float x = point[0] / rect.width(), y = point[1] / rect.height();
        int width = image().getWidth(), height = image().getHeight();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                changed = pinching = false;
                hit = -1;
                touchX = event.getX();
                touchY = event.getY();
                downX = x;
                downY = y;
                for (int i = Math.min(bounds.size(), document.boxes().size()) - 1; i >= 0; i--) {
                    RectF area = bounds.get(i);
                    if (!area.contains(x * width, y * height)) continue;
                    hit = i;
                    startX = area.centerX() / width;
                    startY = area.centerY() / height;
                    document.select(i);
                    invalidate();
                    break;
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() == 2 && document.selected() != null) {
                    pinching = true;
                    span = Math.max(1, distance(event));
                    initialSize = document.selected().size;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                Box box = document.selected();
                if (box == null) break;
                if (pinching && event.getPointerCount() == 2) {
                    int size = Math.round(clamp(initialSize * distance(event) / span, FONT_SIZES.MIN, FONT_SIZES.MAX));
                    if (size != box.size) {
                        beginChange();
                        box.size = size;
                    }
                } else if (!pinching && hit >= 0 && (changed || Math.hypot(event.getX() - touchX, event.getY() - touchY) > slop)) {
                    beginChange();
                    box.x = clamp(startX + x - downX, 0, 1);
                    box.y = clamp(startY + y - downY, 0, 1);
                }
                invalidate();
                break;
            case MotionEvent.ACTION_UP:
                if (!changed && !pinching) {
                    document.select(hit);
                    performClick();
                }
                listener.selectionChanged(!changed && !pinching && hit >= 0);
                break;
            case MotionEvent.ACTION_CANCEL:
                listener.selectionChanged(false);
                break;
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }
}
