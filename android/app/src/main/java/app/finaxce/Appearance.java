package app.finaxce;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;

enum Appearance {
    CANOPY("Canopy", "Forest green · luminous grain", false, true,
            0xff0d1b13, 0xff192820, 0xff263a2b, 0xff365142, 0xfff0f6e9, 0xffaebfb0,
            0xffd7f88b, 0xff23351a, 0xffd7f88b, 0xff8dd8ad, 0xffffaa9d, 0xff193728,
            0xfff5ffe8, 0xffd7e8ce, 0xffd7f88b, 0xff89d1a7),
    DAYBREAK("Daybreak", "Mint glass · citron", true, false,
            0xffe8f3eb, 0xfff9fcf7, 0xffe0ede2, 0xffc7d9cd, 0xff172b21, 0xff4b6357,
            0xffdffc74, 0xff263518, 0xff2c6548, 0xff21674f, 0xffa43444, 0xffeffa99,
            0xff202b1b, 0xff3d5334, 0xff275a32, 0xff386656),
    AFTERHOURS("Afterhours", "Plum glass · molten copper", false, true,
            0xff161221, 0xff231c31, 0xff312640, 0xff473858, 0xfffaf3fb, 0xffc3b2cc,
            0xffeefa96, 0xff292719, 0xffeefa96, 0xff9fdacb, 0xffffabac, 0xff302039,
            0xfffff7f6, 0xffead9e7, 0xffeefa96, 0xffb4ddd7),
    COBALT("Cobalt", "Midnight blue · studio photography", true, false,
            0xffe9eef6, 0xfffcfdff, 0xffdce6f3, 0xffcad8ec, 0xff142039, 0xff4d617e,
            0xff183fae, 0xfff9fbff, 0xff193f9c, 0xff167057, 0xffa43548, 0xff091c3c,
            0xfff6f9ff, 0xffdce8fa, 0xffd6eeff, 0xffa4e0d6),
    MYSTERY("???", "???", false, true,
            0xff1b1225, 0xff29203a, 0xff362b46, 0xff523956, 0xffffeff8, 0xffd4bfd8,
            0xffffaedb, 0xff35192d, 0xffffb6dc, 0xff9aeee4, 0xffffa4a6, 0xff23142f,
            0xffffedf7, 0xffebd3e7, 0xffffaedb, 0xffa0eee8),
    GRID_LEGENDS("Grid Legends", "Asphalt · racing red", false, false,
            0xff171716, 0xff242220, 0xff312e29, 0xff49413b, 0xfffff4e6, 0xffd0bfb2,
            0xffffb16e, 0xff2f1911, 0xffffbc85, 0xffafe4cb, 0xffff9b92, 0xff231819,
            0xfffff2e8, 0xffead2c3, 0xffffad76, 0xffa2dbbf);

    final String label;
    final String description;
    final boolean light;
    final boolean serifBalance;
    final int background;
    final int surface;
    final int raised;
    final int line;
    final int ink;
    final int muted;
    final int accent;
    final int onAccent;
    final int action;
    final int positive;
    final int danger;
    final int heroBase;
    final int heroInk;
    final int heroMuted;
    final int heroAccent;
    final int heroPositive;

    Appearance(String label, String description, boolean light, boolean serifBalance,
               int background, int surface, int raised, int line, int ink, int muted,
               int accent, int onAccent, int action, int positive, int danger, int heroBase,
               int heroInk, int heroMuted, int heroAccent, int heroPositive) {
        this.label = label;
        this.description = description;
        this.light = light;
        this.serifBalance = serifBalance;
        this.background = background;
        this.surface = surface;
        this.raised = raised;
        this.line = line;
        this.ink = ink;
        this.muted = muted;
        this.accent = accent;
        this.onAccent = onAccent;
        this.action = action;
        this.positive = positive;
        this.danger = danger;
        this.heroBase = heroBase;
        this.heroInk = heroInk;
        this.heroMuted = heroMuted;
        this.heroAccent = heroAccent;
        this.heroPositive = heroPositive;
    }

    static Appearance fromPreference(String value) {
        for (Appearance theme : values()) {
            if (theme.name().equals(value)) return theme;
        }
        return CANOPY;
    }

    Context widgetContext(Context base) {
        int style;
        switch (this) {
            case DAYBREAK: style = R.style.WidgetTheme_Daybreak; break;
            case AFTERHOURS: style = R.style.WidgetTheme_Afterhours; break;
            case COBALT: style = R.style.WidgetTheme_Cobalt; break;
            case MYSTERY: style = R.style.WidgetTheme_Mystery; break;
            case GRID_LEGENDS: style = R.style.WidgetTheme_GridLegends; break;
            default: style = R.style.Theme_Finaxce; break;
        }
        return new ContextThemeWrapper(base, style);
    }

    int expenseLine() {
        return this == DAYBREAK ? 0xff28687e : positive;
    }

    int categoryInk(int color) {
        return mix(color, light ? ink : 0xffffffff, light ? .66f : .10f);
    }

    int swatch(int color) {
        return mix(color, surface, light ? .12f : .01f);
    }

    static int alpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    static int mix(int start, int end, float amount) {
        return Color.rgb(
                Math.round(Color.red(start) + (Color.red(end) - Color.red(start)) * amount),
                Math.round(Color.green(start) + (Color.green(end) - Color.green(start)) * amount),
                Math.round(Color.blue(start) + (Color.blue(end) - Color.blue(start)) * amount));
    }
}

final class Typography {
    final Typeface regular;
    final Typeface medium;
    final Typeface bold;
    final Typeface display;

    Typography(Context context) {
        regular = sans(context, 420);
        medium = sans(context, 560);
        bold = sans(context, 700);
        display = Typeface.createFromAsset(context.getAssets(), "fonts/instrument-serif.ttf");
    }

    private Typeface sans(Context context, int weight) {
        return new Typeface.Builder(context.getAssets(), "fonts/manrope.ttf")
                .setFontVariationSettings("'wght' " + weight)
                .build();
    }
}
