package app.finaxce;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.util.function.Consumer;
import java.util.Objects;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class LedgerRows {
    private LedgerRows() {}

    static final class Row extends LinearLayout {
        private final UiKit ui;
        private final LocalDate today;
        private final boolean detailed;
        private final TextView title;
        private final TextView subtitle;
        private final TextView value;
        private final TextView date;
        private final FrameLayout tile;
        private String oldIcon;
        private Ledger.Entry bound;

        Row(UiKit ui, LocalDate today, boolean detailed, Consumer<Ledger.Entry> edit) {
            super(ui.context);
            this.ui = ui;
            this.today = today;
            this.detailed = detailed;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(ui.dp(67));
            setPadding(ui.dp(detailed ? 12 : 1), ui.dp(7), ui.dp(detailed ? 12 : 1), ui.dp(7));
            setBackground(ui.touch(ui.theme.surface, detailed ? 18 : 10));
            setFocusable(true);
            setOnClickListener(view -> {
                if (bound != null) edit.accept(bound);
            });

            tile = new FrameLayout(ui.context);
            addView(tile, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
            LinearLayout text = ui.column();
            title = ui.text("", 15, ui.theme.ink, true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));
            subtitle = ui.text("", 12, ui.theme.muted, false);
            ui.addBelow(text, subtitle, MATCH, WRAP, 2);
            LinearLayout.LayoutParams body = new LinearLayout.LayoutParams(0, WRAP, 1f);
            body.setMarginStart(ui.dp(9));
            body.setMarginEnd(ui.dp(8));
            addView(text, body);

            LinearLayout details = ui.column();
            details.setGravity(Gravity.END);
            value = ui.text("", 15, ui.theme.ink, true);
            value.setMaxLines(1);
            details.addView(value, new LinearLayout.LayoutParams(WRAP, WRAP));
            date = ui.text("", 12, ui.theme.muted, false);
            ui.addBelow(details, date, WRAP, WRAP, 3);
            addView(details, new LinearLayout.LayoutParams(WRAP, WRAP));
        }

        void bind(Ledger.Entry entry) {
            bound = entry;
            boolean transfer = entry.isTransfer();
            String icon = transfer ? "transactions" : entry.category.icon;
            int color = transfer ? ui.theme.action : entry.category.color;
            String style = icon + color;
            if (!style.equals(oldIcon)) {
                oldIcon = style;
                tile.removeAllViews();
                tile.setBackground(ui.block(ui.mutedTile(color), 12));
                tile.addView(new Art.Icon(ui.context, icon, ui.theme.categoryInk(color)),
                        new FrameLayout.LayoutParams(ui.dp(21), ui.dp(21), Gravity.CENTER));
            }
            title.setText(entry.description);
            String category = transfer ? entry.account.label + " → " + entry.destination.label
                    : entry.category.label + (detailed ? " · " + entry.account.label : "");
            subtitle.setText(category);
            String amount = ui.money(entry.cents);
            value.setText(transfer ? amount : (entry.category.income ? "+" : "−") + amount);
            value.setTextColor(!transfer && entry.category.income ? ui.theme.positive : ui.theme.ink);
            String day = entry.date.format(Ledger.DAY);
            if (entry.date.getYear() != today.getYear()) day += ", " + entry.date.getYear();
            date.setText(day);
            setContentDescription(entry.description + ", " + category + ", "
                    + (transfer ? "transfer " : entry.category.income ? "income " : "expense ") + amount + ", " + day + ". Edit transaction");
        }
    }

    static final class ActivityAdapter extends ListAdapter<Ledger.Entry, ActivityAdapter.Holder> {
        private final UiKit ui;
        private final LocalDate today;
        private final Consumer<Ledger.Entry> edit;

        ActivityAdapter(UiKit ui, LocalDate today, Consumer<Ledger.Entry> edit) {
            super(new DiffUtil.ItemCallback<Ledger.Entry>() {
                @Override public boolean areItemsTheSame(Ledger.Entry first, Ledger.Entry second) {
                    return first.id.equals(second.id);
                }

                @Override public boolean areContentsTheSame(Ledger.Entry first, Ledger.Entry second) {
                    return first == second || (first.cents == second.cents && Objects.equals(first.category, second.category)
                            && first.account == second.account && first.destination == second.destination && first.date.equals(second.date)
                            && first.description.equals(second.description));
                }
            });
            this.ui = ui;
            this.today = today;
            this.edit = edit;
        }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            Row row = new Row(ui, today, true, edit);
            RecyclerView.LayoutParams space = new RecyclerView.LayoutParams(MATCH, WRAP);
            space.bottomMargin = ui.dp(6);
            row.setLayoutParams(space);
            return new Holder(row);
        }

        @Override public void onBindViewHolder(Holder holder, int position) {
            holder.row.bind(getItem(position));
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final Row row;

            Holder(Row row) {
                super(row);
                this.row = row;
            }
        }
    }

    static final class HeaderAdapter extends RecyclerView.Adapter<HeaderAdapter.Holder> {
        private final View header;

        HeaderAdapter(View header) {
            this.header = header;
        }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new Holder(header);
        }

        @Override public void onBindViewHolder(Holder holder, int position) {}

        @Override public int getItemCount() {
            return 1;
        }

        static final class Holder extends RecyclerView.ViewHolder {
            Holder(View view) {
                super(view);
            }
        }
    }

}
