package com.songliste.platinum;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AbsListView;
import android.widget.ListView;

/** Schmale Schnellscroll-Leiste mit eigenem Platz neben der Liste. */
final class ScrollHandle extends View {
    private final ListView list;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private int first, visible, total;
    private boolean dragging;
    private float dragY;

    ScrollHandle(Context c, ListView list) {
        super(c);
        this.list = list;
        dp = getResources().getDisplayMetrics().density;
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int state) { }

            @Override public void onScroll(AbsListView v, int f, int n, int count) {
                if (f == first && n == visible && count == total) return;
                first = f;
                visible = n;
                total = count;
                invalidate();
            }
        });
    }

    private boolean needed() { return visible > 0 && total > visible * 2; }

    private float handle() { return Math.min(52 * dp, getHeight() / 2f); }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!needed()) return;
        float h = handle(), room = getHeight() - h;
        float y = dragging ? dragY : room * Math.min(1f, first / (float) (total - visible));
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
            list.setSelection(Math.round(dragY / room * Math.max(0, total - visible + 1)));
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            dragging = false;
        }
        invalidate();
        return true;
    }
}
