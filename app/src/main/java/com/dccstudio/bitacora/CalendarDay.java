package com.dccstudio.bitacora;

import android.graphics.*;
import android.view.View;

// The day and its circle share one center. The count is drawn independently above them.
final class CalendarDay extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final Palette colors;
    private final String day, count;
    private final boolean today;
    private final float density;

    CalendarDay(MainActivity app, int number, int tasks, boolean selected, boolean today) {
        super(app);
        this.colors = app.colors;
        this.today = today;
        day = String.valueOf(number);
        count = tasks == 0 ? "" : String.valueOf(tasks);
        density = getResources().getDisplayMetrics().density;
        setSelected(selected);
        setFocusable(true);
        setMinimumHeight(app.dp(60));
    }

    private void number(Canvas canvas, String value, float x, float y, float maxWidth, int color) {
        paint.setColor(color);
        float width = paint.measureText(value);
        if (width > maxWidth) paint.setTextSize(paint.getTextSize() * maxWidth / width);
        paint.getTextBounds(value,0,value.length(),bounds);
        canvas.drawText(value,x-bounds.exactCenterX(),y-bounds.exactCenterY(),paint);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float x = getWidth()/2f, y = getHeight()/2f;
        float radius = Math.min(18*density,x-2*density);
        if (radius <= 0) return;
        if (isSelected() || today || isFocused() || isPressed()) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(isSelected() ? colors.accent : colors.tint);
            canvas.drawCircle(x,y,radius,paint);
            if (!isSelected() && (today || isFocused())) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f*density);
                paint.setColor(colors.accent);
                canvas.drawCircle(x,y,radius,paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(isSelected() || today ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(Math.min(16*density*getResources().getConfiguration().fontScale,20*density));
        number(canvas,day,x,y,1.6f*radius,isSelected() ? colors.onAccent : colors.text);
        if (count.isEmpty()) return;

        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(11*density);
        float half = Math.min(x-density,Math.max(9*density,paint.measureText(count)/2+4*density));
        paint.setColor(colors.surface);
        canvas.drawRoundRect(x-half-density,0,x+half+density,20*density,10*density,10*density,paint);
        paint.setColor(colors.badge);
        canvas.drawRoundRect(x-half,density,x+half,19*density,9*density,9*density,paint);
        number(canvas,count,x,10*density,2*half-4*density,colors.onBadge);
    }
}
