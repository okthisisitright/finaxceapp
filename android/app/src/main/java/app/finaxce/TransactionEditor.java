package app.finaxce;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class TransactionEditor {
    private TransactionEditor() {}

    static void show(UiKit ui, Ledger.Entry previous, LocalDate today, Predicate<Ledger.Entry> save,
                     Consumer<Ledger.Entry> confirmDelete) {
        Appearance theme = ui.theme;
        LinearLayout body = ui.editorLayout();
        body.setFocusableInTouchMode(true);

        boolean income = previous != null && previous.category.income;
        List<Ledger.Category> categories = Ledger.categories(income);
        int categoryIndex = categories.indexOf(previous == null ? Ledger.Category.FOOD : previous.category);
        Spinner category = ui.spinner(categories, categoryIndex, "Category");
        body.addView(typeSelector(ui, income, category), new LinearLayout.LayoutParams(MATCH, WRAP));

        EditText description = ui.input("e.g. Groceries", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        description.setSingleLine(true);
        description.setFilters(new InputFilter[] {new InputFilter.LengthFilter(90)});
        if (previous != null) description.setText(previous.description);
        ui.addBelow(body, ui.labeled("Description", description), MATCH, WRAP, 13);

        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (previous != null) amount.setText(BigDecimal.valueOf(previous.cents, 2).toPlainString());
        LinearLayout categorization = ui.row();
        categorization.setGravity(Gravity.TOP);
        categorization.addView(ui.labeled("Amount (USD)", amount), ui.weighted(0));
        categorization.addView(ui.labeled("Category", category), ui.weighted(10));
        ui.addBelow(body, categorization, MATCH, WRAP, 11);

        Spinner account = ui.spinner(Arrays.asList(Ledger.Account.values()),
                previous == null ? 0 : previous.account.ordinal(), "Account");
        LocalDate initial = previous == null ? today : previous.date;
        LocalDate[] selectedDate = {initial};
        Button date = ui.button(initial.format(Ledger.DAY), theme.ink, theme.raised, theme.line, 48);
        date.setContentDescription("Change date, " + initial);
        date.setOnClickListener(view -> datePicker(ui, date, selectedDate));
        LinearLayout accountAndDate = ui.row();
        accountAndDate.setGravity(Gravity.TOP);
        accountAndDate.addView(ui.labeled("Account", account), ui.weighted(0));
        accountAndDate.addView(ui.labeled("Date", date), ui.weighted(10));
        ui.addBelow(body, accountAndDate, MATCH, WRAP, 11);

        AlertDialog.Builder builder = new AlertDialog.Builder(ui.context)
                .setTitle(previous == null ? "Add transaction" : "Edit transaction")
                .setView(ui.editorScroll(body))
                .setNegativeButton("Cancel", null)
                .setPositiveButton(previous == null ? "Add" : "Save", null);
        if (previous != null) builder.setNeutralButton("Delete", (dialog, which) -> confirmDelete.accept(previous));
        AlertDialog dialog = builder.create();
        body.requestFocus();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            if (previous == null) {
                window.setGravity(Gravity.BOTTOM);
                window.setWindowAnimations(ValueAnimator.areAnimatorsEnabled() ? R.style.QuickTransactionAnimation : 0);
            }
        }
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = description.getText().toString().trim();
            if (name.isEmpty()) {
                description.setError("Enter a description");
                description.requestFocus();
                return;
            }
            Long cents = ui.readAmount(amount, false);
            if (cents == null) return;
            if (selectedDate[0].isAfter(LocalDate.now())) {
                Toast.makeText(ui.context, "Choose today or an earlier date.", Toast.LENGTH_SHORT).show();
                return;
            }
            Ledger.Entry entry = Ledger.Entry.create(previous, name, selectedDate[0], cents,
                    (Ledger.Category) category.getSelectedItem(), (Ledger.Account) account.getSelectedItem());
            if (save.test(entry)) dialog.dismiss();
        });
    }

    private static LinearLayout typeSelector(UiKit ui, boolean income, Spinner category) {
        Appearance theme = ui.theme;
        LinearLayout types = ui.row();
        Button expense = ui.button("Expense", theme.muted, theme.raised, theme.line, 48);
        Button payment = ui.button("Income", theme.muted, theme.raised, theme.line, 48);
        ui.styleChoice(expense, !income);
        ui.styleChoice(payment, income);
        expense.setOnClickListener(view -> {
            if (expense.isSelected()) return;
            ui.styleChoice(expense, true);
            ui.styleChoice(payment, false);
            List<Ledger.Category> options = Ledger.categories(false);
            ui.attachOptions(category, options, options.indexOf(Ledger.Category.FOOD));
        });
        payment.setOnClickListener(view -> {
            if (payment.isSelected()) return;
            ui.styleChoice(expense, false);
            ui.styleChoice(payment, true);
            ui.attachOptions(category, Ledger.categories(true), 0);
        });
        types.addView(expense, ui.weighted(0));
        types.addView(payment, ui.weighted(8));
        return types;
    }

    private static void datePicker(UiKit ui, Button label, LocalDate[] selected) {
        LocalDate initial = selected[0];
        DatePickerDialog picker = new DatePickerDialog(ui.context, (ignored, year, monthIndex, day) -> {
            selected[0] = LocalDate.of(year, monthIndex + 1, day);
            label.setText(selected[0].format(Ledger.DAY));
            label.setContentDescription("Change date, " + selected[0]);
        }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());
        picker.show();
    }
}
