package app.finaxce;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.List;

final class Art {
    private Art() {}

    static final class Flow extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Picture drawing = new Picture();
        private final List<Ledger.FlowPoint> points;
        private final float density;
        private final Appearance appearance;
        private final Typeface typeface;

        Flow(Context context, List<Ledger.FlowPoint> points, Appearance appearance, Typeface typeface, Ledger.Currency currency) {
            super(context);
            this.points = points;
            this.appearance = appearance;
            this.typeface = typeface;
            density = getResources().getDisplayMetrics().density;
            StringBuilder description = new StringBuilder("Cash flow. ");
            for (Ledger.FlowPoint point : points) {
                description.append(point.label).append(", income ").append(currency.money(point.totals.income))
                        .append(", expenses ").append(currency.money(point.totals.expenses)).append(". ");
            }
            setContentDescription(description);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawPicture(drawing);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (width <= 0 || height <= 0) return;
            Canvas recording = drawing.beginRecording(width, height);
            plot(recording, width, height);
            drawing.endRecording();
        }

        private void plot(Canvas canvas, float width, float height) {
            if (width < 70 * density || height < 60 * density) return;
            float left = 41 * density;
            float right = width - 9 * density;
            float top = 12 * density;
            float bottom = height - 28 * density;

            long maximum = 10000;
            for (Ledger.FlowPoint point : points) {
                maximum = Math.max(maximum, Math.max(point.totals.income, point.totals.expenses));
            }
            double magnitude = Math.pow(10, Math.floor(Math.log10(maximum / 4d)));
            long step = (long) (Math.ceil(maximum / 4d / magnitude) * magnitude);

            paint.setTypeface(typeface);
            paint.setTextSize(11 * density);
            paint.setStrokeWidth(density);
            for (int i = 0; i <= 4; i++) {
                float y = top + (bottom - top) * i / 4;
                paint.setColor(appearance.muted);
                canvas.drawText(axisLabel((4 - i) * step), 0, y + 4 * density, paint);
                paint.setColor(appearance.line);
                canvas.drawLine(left, y, right, y, paint);
            }

            float[] x = new float[points.size()];
            for (int index = 0; index < points.size(); index++) {
                x[index] = points.size() == 1 ? (left + right) / 2 : left + (right - left) * index / (points.size() - 1);
                if (points.size() > 4 && index % 2 != 0 && index != points.size() - 1) continue;
                String label = points.get(index).label;
                float textWidth = paint.measureText(label);
                float textStart = Math.max(left, Math.min(width - textWidth, x[index] - textWidth / 2));
                paint.setColor(appearance.muted);
                canvas.drawText(label, textStart, height - 7 * density, paint);
            }

            drawSeries(canvas, x, top, bottom, step * 4, false, appearance.expenseLine());
            drawSeries(canvas, x, top, bottom, step * 4, true, appearance.action);
        }

        private String axisLabel(long cents) {
            if (cents < 100000) return Long.toString(cents / 100);
            long tenths = cents / 10000;
            return Long.toString(tenths / 10) + (tenths % 10 == 0 ? "" : "." + tenths % 10) + "k";
        }

        private void drawSeries(Canvas canvas, float[] coordinates, float top, float bottom, long ceiling,
                                boolean income, int color) {
            float[] y = new float[coordinates.length];
            Path line = new Path();
            for (int index = 0; index < coordinates.length; index++) {
                Ledger.Totals totals = points.get(index).totals;
                long value = income ? totals.income : totals.expenses;
                y[index] = bottom - (bottom - top) * value / ceiling;
                if (index == 0) line.moveTo(coordinates[index], y[index]);
                else {
                    float midpoint = (coordinates[index - 1] + coordinates[index]) / 2;
                    line.cubicTo(midpoint, y[index - 1], midpoint, y[index], coordinates[index], y[index]);
                }
            }

            if (income && coordinates.length > 1) {
                Path fill = new Path(line);
                fill.lineTo(coordinates[coordinates.length - 1], bottom);
                fill.lineTo(coordinates[0], bottom);
                fill.close();
                paint.setShader(new LinearGradient(0, top, 0, bottom, Appearance.alpha(color, 50), Appearance.alpha(color, 0), Shader.TileMode.CLAMP));
                canvas.drawPath(fill, paint);
                paint.setShader(null);
            }

            paint.setColor(color);
            paint.setStrokeWidth(2.1f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(line, paint);
            paint.setStyle(Paint.Style.FILL);
            if (coordinates.length == 1) canvas.drawCircle(coordinates[0], y[0], 3 * density, paint);
        }
    }

    static final class Ring extends View {
        private final long[] values;
        private final int[] colors;
        private final long total;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Ring(Context context, long[] values, int[] colors, long total) {
            super(context);
            this.values = values;
            this.colors = colors;
            this.total = total;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float center = Math.min(getWidth(), getHeight()) / 2f;
            float stroke = getResources().getDisplayMetrics().density * 13;
            float edge = stroke / 2 + 1;
            float start = -128;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            for (int index = 0; index < values.length; index++) {
                float sweep = 360f * values[index] / total;
                if (sweep <= 0) continue;
                paint.setColor(colors[index]);
                canvas.drawArc(edge, edge, center * 2 - edge, center * 2 - edge, start, sweep, false, paint);
                start += sweep;
            }
        }
    }

    static final class Icon extends View {
        private final String name;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(Context context, String name, int color) {
            super(context);
            this.name = name;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.65f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void color(int color) {
            if (paint.getColor() == color) return;
            paint.setColor(color);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(getWidth() / 24f, getHeight() / 24f);
            switch (name) {
                case "add":
                    line(canvas, 5, 12, 19, 12);
                    line(canvas, 12, 5, 12, 19);
                    break;
                case "settings":
                    canvas.drawCircle(12, 12, 7.2f, paint);
                    canvas.drawCircle(12, 12, 2.7f, paint);
                    for (int tooth = 0; tooth < 8; tooth++) {
                        double angle = tooth * Math.PI / 4;
                        float x = (float) Math.cos(angle);
                        float y = (float) Math.sin(angle);
                        canvas.drawLine(12 + x * 7.2f, 12 + y * 7.2f, 12 + x * 9.2f, 12 + y * 9.2f, paint);
                    }
                    break;
                case "palette":
                    canvas.drawArc(3, 3, 21, 21, 15, 305, false, paint);
                    line(canvas, 20.5f, 14.1f, 16.4f, 14.1f, 14.5f, 16, 15.4f, 19.5f);
                    canvas.drawCircle(8, 10, .75f, paint);
                    canvas.drawCircle(12, 7, .75f, paint);
                    canvas.drawCircle(16, 9, .75f, paint);
                    break;
                case "check":
                    line(canvas, 5, 12, 10, 17, 20, 7);
                    break;
                case "info":
                    canvas.drawCircle(12, 12, 8, paint);
                    canvas.drawCircle(12, 8, .45f, paint);
                    line(canvas, 12, 11, 12, 16);
                    break;
                case "close":
                    line(canvas, 6, 6, 18, 18);
                    line(canvas, 18, 6, 6, 18);
                    break;
                case "home":
                    line(canvas, 3.5f, 11.5f, 12, 4, 20.5f, 11.5f);
                    line(canvas, 6, 10, 6, 20, 10, 20, 10, 14, 14, 14, 14, 20, 18, 20, 18, 10);
                    break;
                case "transactions":
                    line(canvas, 4, 8, 19, 8, 15, 4);
                    line(canvas, 19, 8, 15, 12);
                    line(canvas, 20, 16, 5, 16, 9, 12);
                    line(canvas, 5, 16, 9, 20);
                    break;
                case "pie":
                    canvas.drawArc(3, 3, 20, 20, 0, 270, true, paint);
                    canvas.drawArc(5, 1, 22, 18, -90, 90, true, paint);
                    break;
                case "wallet":
                    canvas.drawRoundRect(3, 6, 21, 19, 3, 3, paint);
                    line(canvas, 4, 6, 17, 3, 18, 6);
                    line(canvas, 21, 11, 16, 11, 14, 13, 16, 15, 21, 15);
                    break;
                case "in":
                    line(canvas, 18, 6, 6, 18, 6, 11);
                    line(canvas, 6, 18, 13, 18);
                    break;
                case "out":
                    line(canvas, 6, 18, 18, 6, 11, 6);
                    line(canvas, 18, 6, 18, 13);
                    break;
                case "eye":
                case "eye-off":
                    canvas.drawOval(3, 6, 21, 18, paint);
                    canvas.drawCircle(12, 12, 2.6f, paint);
                    if (name.equals("eye-off")) line(canvas, 4, 4, 20, 20);
                    break;
                case "basket":
                    line(canvas, 4, 10, 20, 10, 18, 19, 6, 19, 4, 10);
                    line(canvas, 8, 10, 11, 5);
                    line(canvas, 16, 10, 13, 5);
                    break;
                case "bag":
                    line(canvas, 6, 8, 18, 8, 20, 20, 4, 20, 6, 8);
                    canvas.drawArc(9, 3, 15, 12, 180, 180, false, paint);
                    break;
                case "transport":
                    canvas.drawRoundRect(5, 8, 19, 17, 2, 2, paint);
                    line(canvas, 7, 8, 8, 4, 16, 4, 17, 8);
                    line(canvas, 8, 17, 8, 20);
                    line(canvas, 16, 17, 16, 20);
                    break;
                case "play":
                    line(canvas, 9, 5, 20, 12, 9, 19, 9, 5);
                    break;
                case "work":
                    canvas.drawRoundRect(4, 8, 20, 20, 2, 2, paint);
                    line(canvas, 8, 8, 8, 4, 16, 4, 16, 8);
                    line(canvas, 4, 13, 20, 13);
                    break;
                case "bank":
                    line(canvas, 3, 8, 12, 3, 21, 8, 3, 8);
                    line(canvas, 3, 20, 21, 20);
                    for (int column = 7; column <= 17; column += 5) line(canvas, column, 11, column, 17);
                    break;
                case "cash":
                    canvas.drawRoundRect(3, 6, 21, 18, 2, 2, paint);
                    canvas.drawCircle(12, 12, 2.5f, paint);
                    break;
                default:
                    for (int dot = 6; dot <= 18; dot += 6) canvas.drawCircle(dot, 12, .65f, paint);
            }
            canvas.restore();
        }

        private void line(Canvas canvas, float... coords) {
            Path path = new Path();
            path.moveTo(coords[0], coords[1]);
            for (int index = 2; index < coords.length; index += 2) path.lineTo(coords[index], coords[index + 1]);
            canvas.drawPath(path, paint);
        }
    }
}
