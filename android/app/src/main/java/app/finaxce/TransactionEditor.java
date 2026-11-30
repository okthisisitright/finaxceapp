package app.finaxce;

import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class TransactionEditor {
    private TransactionEditor() {}

    static Panels.Surface show(UiKit ui, Ledger.Entry previous, LocalDate today, boolean startWithIncome,
                               Predicate<Ledger.Entry> save, BiConsumer<Ledger.Entry, Runnable> confirmDelete) {
        return show(ui, previous, today, startWithIncome, null, save, confirmDelete, null);
    }

    static Panels.Surface receipt(UiKit ui, ReceiptInbox.Item receipt, Ledger.Entry previous,
                                  Predicate<Ledger.Entry> save, BiConsumer<Ledger.Entry, Runnable> confirmDelete,
                                  java.util.function.Consumer<Runnable> discard) {
        return show(ui, previous, LocalDate.now(), false, receipt, save, confirmDelete, discard);
    }

    private static Panels.Surface show(UiKit ui, Ledger.Entry previous, LocalDate today, boolean startWithIncome,
                                       ReceiptInbox.Item receipt, Predicate<Ledger.Entry> save,
                                       BiConsumer<Ledger.Entry, Runnable> confirmDelete,
                                       java.util.function.Consumer<Runnable> discard) {
        Appearance theme = ui.theme;
        LinearLayout body = ui.column();
        body.setFocusableInTouchMode(true);

        Ledger.Category initialCategory = startWithIncome ? Ledger.Category.SALARY : Ledger.Category.FOOD;
        if (receipt != null) initialCategory = receipt.direction == null ? null : receipt.category();
        Ledger.Category[] category = {previous == null ? initialCategory : previous.category};
        if (receipt != null) {
            String message = previous == null ? "Confirm the amount, date and type before adding this receipt."
                    : "This entry is in your ledger. Add a description and category when you’re ready.";
            TextView prompt = ui.text(message, 14, theme.muted, false);
            ui.addBelow(body, prompt, MATCH, WRAP, 0);
        }
        LinearLayout categoryField = ui.column();
        showCategory(ui, categoryField, category);
        TextView typeError = ui.text("Choose Expense or Income", 12, theme.danger, true);
        typeError.setVisibility(android.view.View.GONE);
        ui.addBelow(body, typeSelector(ui, category, () -> {
            typeError.setVisibility(android.view.View.GONE);
            showCategory(ui, categoryField, category);
        }), MATCH, WRAP, receipt == null ? 0 : 11);
        ui.addBelow(body, typeError, MATCH, WRAP, 5);

        EditText description = ui.input(receipt == null ? "e.g. Groceries" : "What was this for?", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        description.setSingleLine(true);
        description.setFilters(new InputFilter[] {new InputFilter.LengthFilter(90)});
        if (previous != null && (receipt == null || !ReceiptInbox.DESCRIPTION.equals(previous.description))) {
            description.setText(previous.description);
        }
        ui.addBelow(body, ui.labeled("Description", description), MATCH, WRAP, 13);

        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Long providedAmount = previous != null ? Long.valueOf(previous.cents) : receipt == null ? null : receipt.cents;
        if (providedAmount != null) amount.setText(BigDecimal.valueOf(providedAmount, 2).toPlainString());
        LinearLayout categorization = ui.row();
        categorization.setGravity(Gravity.TOP);
        categorization.addView(ui.labeled("Amount (PKR)", amount), ui.weighted(0));
        categorization.addView(categoryField, ui.weighted(10));
        ui.addBelow(body, categorization, MATCH, WRAP, 11);

        Ledger.Account[] account = {previous != null ? previous.account
                : receipt != null ? receipt.account : Ledger.Account.CHECKING};
        Button accountButton = Panels.choiceField(ui, "Account", Arrays.asList(Ledger.Account.values()),
                account[0], selected -> account[0] = selected);
        LocalDate initial = previous != null ? previous.date : receipt != null ? receipt.date : today;
        LocalDate[] selectedDate = {initial};
        Button date = ui.button(initial == null ? "Choose date" : initial.format(Ledger.DAY), theme.ink, theme.raised, 48);
        date.setContentDescription(initial == null ? "Choose date" : "Change date, " + initial);
        date.setOnClickListener(view -> Panels.date(ui, selectedDate[0] == null ? today : selectedDate[0], LocalDate.now(), chosen -> {
            selectedDate[0] = chosen;
            date.setText(chosen.format(Ledger.DAY));
            date.setContentDescription("Change date, " + chosen);
        }));
        LinearLayout accountAndDate = ui.row();
        accountAndDate.setGravity(Gravity.TOP);
        accountAndDate.addView(ui.labeled("Account", accountButton), ui.weighted(0));
        accountAndDate.addView(ui.labeled("Date", date), ui.weighted(10));
        ui.addBelow(body, accountAndDate, MATCH, WRAP, 11);

        String title = receipt != null ? "JazzCash receipt" : previous == null ? "Add transaction" : "Edit transaction";
        Panels.Surface dialog = new Panels.Surface(ui, title, body, true);
        if (previous != null) dialog.action("Delete", false, true,
                () -> confirmDelete.accept(previous, dialog::dismissNow));
        else if (discard != null) dialog.action("Dismiss receipt", false, true, () -> discard.accept(dialog::dismissNow));
        dialog.action("Cancel", false, false, dialog::dismiss);
        dialog.action(previous == null ? "Add" : "Save", true, false, () -> {
            if (category[0] == null) {
                typeError.setVisibility(android.view.View.VISIBLE);
                typeError.announceForAccessibility(typeError.getText());
                return;
            }
            typeError.setVisibility(android.view.View.GONE);
            String name = description.getText().toString().trim();
            if (name.isEmpty()) {
                ui.error(description, "Enter a description");
                return;
            }
            Long cents = ui.readAmount(amount, false);
            if (cents == null) return;
            if (selectedDate[0] == null) {
                date.performClick();
                return;
            }
            if (selectedDate[0].isAfter(LocalDate.now())) {
                date.announceForAccessibility("Choose today or an earlier date.");
                return;
            }
            Ledger.Entry entry = Ledger.Entry.create(previous, name, selectedDate[0], cents,
                    category[0], account[0]);
            if (save.test(entry)) dialog.dismiss();
        });
        dialog.show();
        return dialog;
    }

    private static void showCategory(UiKit ui, LinearLayout field, Ledger.Category[] category) {
        field.removeAllViews();
        if (category[0] == null) {
            field.addView(ui.labeled("Category", ui.text("Choose a type first", 13, ui.theme.muted, false)));
            return;
        }
        field.addView(ui.labeled("Category", Panels.choiceField(ui, "Category", Ledger.categories(category[0].income),
                category[0], selected -> category[0] = selected)));
    }

    private static LinearLayout typeSelector(UiKit ui, Ledger.Category[] category, Runnable updateCategory) {
        Appearance theme = ui.theme;
        LinearLayout types = ui.row();
        Button expense = ui.button("Expense", theme.muted, theme.raised, 48);
        Button income = ui.button("Income", theme.muted, theme.raised, 48);
        ui.styleChoice(expense, category[0] != null && !category[0].income);
        ui.styleChoice(income, category[0] != null && category[0].income);
        expense.setOnClickListener(view -> {
            if (expense.isSelected()) return;
            category[0] = Ledger.Category.FOOD;
            ui.styleChoice(expense, true);
            ui.styleChoice(income, false);
            updateCategory.run();
        });
        income.setOnClickListener(view -> {
            if (income.isSelected()) return;
            category[0] = Ledger.categories(true).get(0);
            ui.styleChoice(expense, false);
            ui.styleChoice(income, true);
            updateCategory.run();
        });
        types.addView(expense, ui.weighted(0));
        types.addView(income, ui.weighted(8));
        return types;
    }
}
