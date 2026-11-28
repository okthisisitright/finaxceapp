package app.finaxce;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class UiKit {
    static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    final Context context;
    final Appearance theme;
    final Typography type;

    UiKit(Context context, Appearance theme, Typography type) {
        this.context = context;
        this.theme = theme;
        this.type = type;
    }

    LinearLayout editorLayout() {
        LinearLayout layout = column();
        layout.setPadding(dp(21), dp(9), dp(21), dp(8));
        return layout;
    }

    ScrollView editorScroll(LinearLayout layout) {
        ScrollView scroll = new ScrollView(context);
        scroll.addView(layout, new ScrollView.LayoutParams(MATCH, WRAP));
        return scroll;
    }

    LinearLayout labeled(String label, View field) {
        if (field.getId() == View.NO_ID) field.setId(View.generateViewId());
        LinearLayout column = column();
        TextView caption = text(label, 13, theme.ink, true);
        caption.setLabelFor(field.getId());
        column.addView(caption);
        addBelow(column, field, MATCH, dp(49), 6);
        return column;
    }

    EditText input(String placeholder, int inputType) {
        EditText input = new EditText(context);
        input.setTextColor(theme.ink);
        input.setHintTextColor(theme.muted);
        input.setTextSize(16);
        input.setTypeface(type.regular);
        input.setHint(placeholder);
        input.setInputType(inputType);
        input.setPadding(dp(11), dp(8), dp(11), dp(8));
        input.setBackground(block(theme.raised, theme.line, 13));
        return input;
    }

    Long readAmount(EditText field, boolean allowZero) {
        try {
            long cents = Ledger.cents(field.getText().toString().replace(',', '.'));
            if (cents > 0 || allowZero) return cents;
            field.setError("Enter an amount greater than zero");
        } catch (IllegalArgumentException exception) {
            field.setError("Enter a USD amount with up to two decimal places");
        }
        field.requestFocus();
        return null;
    }

    Spinner spinner(List<?> options, int selected, String description) {
        Spinner spinner = new Spinner(context, Spinner.MODE_DROPDOWN);
        spinner.setContentDescription(description);
        spinner.setMinimumHeight(dp(46));
        attachOptions(spinner, options, selected);
        return spinner;
    }

    void attachOptions(Spinner spinner, List<?> options, int selected) {
        List<String> labels = new ArrayList<>();
        for (Object option : options) labels.add(option.toString());
        ArrayAdapter<Object> adapter = new ArrayAdapter<Object>(context, android.R.layout.simple_spinner_item, new ArrayList<>(options)) {
            @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convert, parent);
                view.setText(labels.get(position));
                view.setTextSize(14);
                view.setTypeface(type.medium);
                view.setTextColor(theme.ink);
                view.setMaxLines(1);
                view.setEllipsize(android.text.TextUtils.TruncateAt.END);
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0, selected));
    }

    void onSelection(Spinner spinner, java.util.function.IntConsumer action) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                action.accept(index);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    LinearLayout sectionHeader(String name) {
        LinearLayout header = row();
        TextView title = text(name, 19, theme.ink, true);
        title.setLetterSpacing(-.019f);
        markHeading(title);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return header;
    }

    LinearLayout legendItem(String label, int color) {
        LinearLayout key = row();
        View dot = new View(context);
        dot.setBackground(block(color, color, 100));
        key.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        addSpaced(key, text(label, 13, theme.muted, false), WRAP, WRAP, 6);
        return key;
    }

    void markHeading(TextView heading) {
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
    }

    TextView text(String value, float size, int color, boolean stronger) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(stronger ? type.medium : type.regular);
        return view;
    }

    Button button(String value, int color, int fill, int border, int height) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextColor(color);
        button.setTextSize(14);
        button.setLetterSpacing(0);
        button.setTypeface(type.bold);
        button.setMinimumHeight(dp(height));
        button.setMinHeight(dp(height));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setPadding(dp(11), 0, dp(11), 0);
        Motion.press(button);
        button.setBackground(touch(fill, border, 10));
        return button;
    }

    LinearLayout card() {
        LinearLayout card = column();
        card.setPadding(dp(18), dp(17), dp(18), dp(17));
        card.setBackground(block(theme.surface, theme.line, 25));
        return card;
    }

    FrameLayout tile(String icon, int color, int fill, int size, int radius) {
        FrameLayout tile = new FrameLayout(context);
        tile.setBackground(block(fill, fill, radius));
        int glyph = Math.min(size - 8, 21);
        tile.addView(new Art.Icon(context, icon, color), new FrameLayout.LayoutParams(dp(glyph), dp(glyph), Gravity.CENTER));
        return tile;
    }

    void styleChoice(Button button, boolean selected) {
        int fill = selected ? theme.accent : theme.raised;
        button.setTextColor(selected ? theme.onAccent : theme.muted);
        button.setBackground(touch(fill, selected ? fill : theme.line, 14));
        button.setSelected(selected);
    }

    int mutedTile(int color) {
        return Appearance.mix(theme.surface, color, theme.light ? .21f : .17f);
    }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    LinearLayout row() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    View divider() {
        View divider = new View(context);
        divider.setBackgroundColor(theme.line);
        divider.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(1)));
        return divider;
    }

    GradientDrawable block(int fill, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (fill != border) shape.setStroke(dp(1), border);
        return shape;
    }

    RippleDrawable touch(int fill, int border, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(Appearance.alpha(theme.action, 55)), block(fill, border, radius),
                block(Color.WHITE, Color.WHITE, radius));
    }

    LinearLayout.LayoutParams weighted(int left) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1f);
        params.setMarginStart(dp(left));
        return params;
    }

    void addBelow(LinearLayout parent, View view, int width, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.topMargin = dp(margin);
        parent.addView(view, params);
    }

    void addSpaced(LinearLayout parent, View view, int width, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMarginStart(dp(margin));
        parent.addView(view, params);
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

}
