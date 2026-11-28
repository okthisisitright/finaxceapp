package app.finaxce;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class ThemePicker {
    private ThemePicker() {}

    static void show(UiKit ui, HeroArt.Pictures pictures, Consumer<Appearance> select) {
        LinearLayout grid = ui.editorLayout();
        grid.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(13));
        AlertDialog dialog = new AlertDialog.Builder(ui.context)
                .setTitle("App theme")
                .setView(ui.editorScroll(grid))
                .setNegativeButton("Close", null)
                .create();

        Appearance[] themes = Appearance.values();
        for (int index = 0; index < themes.length; index += 2) {
            LinearLayout row = ui.row();
            row.setGravity(Gravity.TOP);
            for (int column = 0; column < 2; column++) {
                Appearance choice = themes[index + column];
                View card = tile(ui, choice, pictures);
                card.setOnClickListener(view -> {
                    dialog.dismiss();
                    select.accept(choice);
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
        tile.setBackground(ui.touch(selected ? ui.theme.raised : ui.theme.surface,
                selected ? ui.theme.action : ui.theme.line, 17));
        tile.setFocusable(true);
        tile.setContentDescription(choice.label + ", " + choice.description + (selected ? ", selected" : ""));
        tile.setSelected(selected);
        Motion.press(tile);

        FrameLayout artwork = new FrameLayout(ui.context);
        artwork.setBackground(ui.block(choice.heroBase, choice.heroBase, 12));
        artwork.setClipToOutline(true);
        artwork.addView(new HeroArt(ui.context, choice, pictures), new FrameLayout.LayoutParams(MATCH, MATCH));
        TextView preview = ui.text("Aa", 33, choice.heroInk, true);
        if (choice.serifBalance) preview.setTypeface(ui.type.display);
        FrameLayout.LayoutParams textSpace = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.START | Gravity.BOTTOM);
        textSpace.setMarginStart(ui.dp(9));
        textSpace.bottomMargin = ui.dp(7);
        artwork.addView(preview, textSpace);
        if (selected) {
            FrameLayout mark = ui.tile("check", choice.onAccent, choice.accent, 23, 20);
            FrameLayout.LayoutParams checkSpace = new FrameLayout.LayoutParams(ui.dp(23), ui.dp(23), Gravity.TOP | Gravity.END);
            checkSpace.setMarginEnd(ui.dp(6));
            checkSpace.topMargin = ui.dp(6);
            artwork.addView(mark, checkSpace);
        }
        tile.addView(artwork, new LinearLayout.LayoutParams(MATCH, ui.dp(75)));

        TextView name = ui.text(choice.label, 15, ui.theme.ink, true);
        name.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.addBelow(tile, name, MATCH, WRAP, 8);
        return tile;
    }
}
