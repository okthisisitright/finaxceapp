package app.finaxce;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.BiConsumer;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class ThemePicker {
    private ThemePicker() {}

    static void show(UiKit ui, HeroArt.Pictures pictures, BiConsumer<Appearance, int[]> select) {
        LinearLayout grid = ui.column();
        Panels.Surface dialog = new Panels.Surface(ui, "App theme", grid, true);

        Appearance[] themes = Appearance.values();
        for (int index = 0; index < themes.length; index += 2) {
            LinearLayout row = ui.row();
            row.setGravity(Gravity.TOP);
            for (int column = 0; column < 2 && index + column < themes.length; column++) {
                Appearance choice = themes[index + column];
                View card = tile(ui, choice, pictures);
                card.setOnClickListener(view -> {
                    int[] origin = new int[2];
                    card.getLocationOnScreen(origin);
                    origin[0] += card.getWidth() / 2;
                    origin[1] += card.getHeight() / 2;
                    dialog.dismissNow();
                    select.accept(choice, origin);
                });
                row.addView(card, ui.weighted(column == 0 ? 0 : 10));
            }
            ui.addBelow(grid, row, MATCH, WRAP, index == 0 ? 0 : 10);
        }
        dialog.show();
    }

    private static View tile(UiKit ui, Appearance choice, HeroArt.Pictures pictures) {
        boolean selected = choice == ui.theme;
        LinearLayout tile = ui.column();
        tile.setPadding(ui.dp(7), ui.dp(7), ui.dp(7), ui.dp(10));
        tile.setBackground(ui.touch(selected ? ui.theme.raised : ui.theme.surface, 17));
        tile.setFocusable(true);
        String description = choice == Appearance.MYSTERY ? choice.label : choice.label + ", " + choice.description;
        tile.setContentDescription(description + (selected ? ", selected" : ""));
        tile.setSelected(selected);
        Motion.press(tile);

        FrameLayout artwork = new FrameLayout(ui.context);
        artwork.setBackground(ui.block(choice.heroBase, 12));
        artwork.setClipToOutline(true);
        boolean mystery = choice == Appearance.MYSTERY;
        if (mystery) {
            artwork.setBackground(ThemeGallery.backdrop(choice, ui.dp(12)));
        } else {
            View art = ThemeGallery.hasArtwork(choice) ? pictures.gallery.preview(ui.context, choice)
                    : new HeroArt(ui.context, choice, pictures);
            artwork.addView(art, new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        TextView preview = ui.text(mystery ? "???" : "Aa", 33, choice.heroInk, true);
        if (choice.serifBalance) preview.setTypeface(ui.type.display);
        FrameLayout.LayoutParams textSpace = new FrameLayout.LayoutParams(WRAP, WRAP,
                mystery ? Gravity.CENTER : Gravity.START | Gravity.BOTTOM);
        if (!mystery) {
            textSpace.setMarginStart(ui.dp(9));
            textSpace.bottomMargin = ui.dp(7);
        }
        artwork.addView(preview, textSpace);
        if (selected) {
            FrameLayout mark = ui.tile("check", choice.onAccent, choice.accent, 23, 20);
            FrameLayout.LayoutParams checkSpace = new FrameLayout.LayoutParams(ui.dp(23), ui.dp(23), Gravity.TOP | Gravity.END);
            checkSpace.setMarginEnd(ui.dp(6));
            checkSpace.topMargin = ui.dp(6);
            artwork.addView(mark, checkSpace);
        }
        tile.addView(artwork, new LinearLayout.LayoutParams(MATCH, ui.dp(90)));

        TextView name = ui.text(choice.label, 15, ui.theme.ink, true);
        name.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.addBelow(tile, name, MATCH, WRAP, 8);
        return tile;
    }
}
