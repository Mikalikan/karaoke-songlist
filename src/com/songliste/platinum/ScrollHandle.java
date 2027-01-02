package com.songliste.platinum;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AbsListView;
import android.widget.ListView;
import android.widget.TextView;

/** Schmale Schnellscroll-Leiste neben der Liste; beim Scrollen zeigt eine Blase die aktuelle Stelle. */
final class ScrollHandle extends View {
    interface Labels { String at(int position); }

    private final ListView list;
    private final TextView bubble;
    private final Labels labels;
    private final Runnable hide;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private int first, visible, total;
    private boolean dragging, scrolling;
    private String label;
    private float dragY;

    ScrollHandle(Context c, ListView list, final TextView bubble, Labels labels) {
        super(c);
        this.list = list;
        this.bubble = bubble;
        this.labels = labels;
        hide = () -> bubble.setVisibility(GONE);
        dp = getResources().getDisplayMetrics().density;
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int state) {
                scrolling = state != SCROLL_STATE_IDLE;
                if (!scrolling && !dragging) hideSoon();
            }

            @Override public void onScroll(AbsListView v, int f, int n, int count) {
                if (f == first && n == visible && count == total) return;
                first = f;
                visible = n;
                total = count;
                if (scrolling && !dragging) showBubble(f);
                invalidate();
            }
        });
    }

    private boolean needed() { return visible > 0 && total > visible * 2; }

    private float top() {
        return dragging ? dragY : (getHeight() - handle()) * Math.min(1f, first / (float) (total - visible));
    }

    private void showBubble(int position) {
        String text = needed() ? labels.at(position) : null;
        removeCallbacks(hide);
        if (text == null) {
            hide.run();
            return;
        }
        if (!text.equals(label)) {
            label = text;
            bubble.setText(text);
        }
        bubble.setTranslationY(top());
        bubble.setVisibility(VISIBLE);
    }

    private void hideSoon() {
        removeCallbacks(hide);
        postDelayed(hide, 500);
    }

    private float handle() { return Math.min(52 * dp, getHeight() / 2f); }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!needed()) return;
        float h = handle(), y = top();
        float mid = getWidth() / 2f, half = (dragging ? 4 : 3) * dp;
        paint.setColor(dragging ? 0xFFFFC53D : 0xFF6F6790);
        canvas.drawRoundRect(mid - half, y, mid + half, y + h, half, half, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN && !needed()) return false;
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
            if (a == MotionEvent.ACTION_DOWN) list.smoothScrollBy(0, 0); // laufendes Scrollen anhalten
            dragging = true;
            float h = handle(), room = Math.max(1, getHeight() - h);
            dragY = Math.max(0, Math.min(room, e.getY() - h / 2));
            int target = Math.round(dragY / room * Math.max(0, total - visible + 1));
            list.setSelection(target);
            showBubble(Math.min(target, total - 1));
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            dragging = false;
            hideSoon();
        }
        invalidate();
        return true;
    }
}
