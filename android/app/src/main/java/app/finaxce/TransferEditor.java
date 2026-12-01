package app.finaxce;

import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static app.finaxce.UiKit.MATCH;
import static app.finaxce.UiKit.WRAP;

final class TransferEditor {
    private TransferEditor() {}

    static Panels.Surface show(UiKit ui, Ledger ledger, Ledger.Entry previous, Ledger.Account presetFrom,
                               Ledger.Account presetTo, Predicate<Ledger.Entry> save,
                               BiConsumer<Ledger.Entry, Runnable> delete) {
        boolean collect = presetFrom != null && presetFrom.kind == Ledger.AccountKind.RECEIVABLE;
        boolean pay = presetTo != null && presetTo.kind == Ledger.AccountKind.PAYABLE;
        LinearLayout form = ui.column();
        LinearLayout accountFields = ui.column();
        TextView hint = ui.text("", 14, ui.theme.muted, false);
        Ledger.Account[] from = {presetFrom == null ? Ledger.Account.CHECKING : presetFrom};
        Ledger.Account[] to = {presetTo == null ? Ledger.Account.SAVINGS : presetTo};
        LocalDate[] chosen = {previous == null ? LocalDate.now() : previous.date};
        if (!Ledger.canTransfer(from[0], to[0])) to[0] = availableTo(ledger, from[0]).get(0);
        Runnable showAvailability = () -> {
            long open = from[0].kind == Ledger.AccountKind.RECEIVABLE ? ledger.balance(from[0], chosen[0])
                    : to[0].kind == Ledger.AccountKind.PAYABLE ? -ledger.balance(to[0], chosen[0]) : 0;
            if (previous != null && (collect || pay)) {
                Ledger.Account obligation = collect ? from[0] : to[0];
                if (previous.inAccount(obligation) && !previous.date.isAfter(chosen[0])) open += previous.cents;
            }
            boolean settlement = from[0].kind == Ledger.AccountKind.RECEIVABLE || to[0].kind == Ledger.AccountKind.PAYABLE;
            hint.setText(settlement ? "Open balance on this date · " + ui.money(open)
                    : "Transfers move balances without changing income or expenses.");
        };
        Runnable[] fields = new Runnable[1];
        fields[0] = () -> {
            accountFields.removeAllViews();
            List<Ledger.Account> senders = new ArrayList<>();
            List<Ledger.Account> recipients = availableTo(ledger, from[0]);
            for (Ledger.Account account : ledger.accounts) {
                if ((!collect || account.id.equals(presetFrom.id))
                        && (pay ? Ledger.canTransfer(account, to[0]) : account.kind != Ledger.AccountKind.PAYABLE)) {
                    senders.add(account);
                }
            }
            if (pay) recipients.removeIf(account -> !account.id.equals(presetTo.id));
            Button sender = Panels.choiceField(ui, "From account", senders, from[0], account -> {
                from[0] = account;
                if (!Ledger.canTransfer(account, to[0])) to[0] = availableTo(ledger, account).get(0);
                fields[0].run();
            });
            Button recipient = Panels.choiceField(ui, "To account", recipients, to[0], account -> {
                to[0] = account;
                showAvailability.run();
            });
            accountFields.addView(ui.labeled("From", sender));
            ui.addBelow(accountFields, ui.labeled("To", recipient), MATCH, WRAP, 9);
            showAvailability.run();
        };
        fields[0].run();
        form.addView(accountFields);
        ui.addBelow(form, hint, MATCH, WRAP, 8);
        EditText amount = ui.input("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText note = ui.input("Optional", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setSingleLine(true);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(90)});
        if (previous != null) {
            amount.setText(BigDecimal.valueOf(previous.cents, 2).toPlainString());
            note.setText(previous.description);
        }
        ui.addBelow(form, ui.labeled("Amount (" + ui.currency.name() + ")", amount), MATCH, WRAP, 11);
        ui.addBelow(form, ui.labeled("Description", note), MATCH, WRAP, 11);
        Button date = ui.button(chosen[0].format(Ledger.DAY), ui.theme.ink, ui.theme.raised, 48);
        date.setContentDescription("Change date, " + chosen[0]);
        date.setOnClickListener(view -> Panels.date(ui, chosen[0], LocalDate.now(), selected -> {
            chosen[0] = selected;
            date.setText(selected.format(Ledger.DAY));
            date.setContentDescription("Change date, " + selected);
            showAvailability.run();
        }));
        ui.addBelow(form, ui.labeled("Date", date), MATCH, WRAP, 11);
        String title = collect ? "Collect payment" : pay ? "Pay balance" : "Transfer money";
        Panels.Surface sheet = new Panels.Surface(ui, previous != null ? "Edit transfer" : title, form, true);
        if (previous != null) sheet.action("Delete", false, true, () -> delete.accept(previous, sheet::dismissNow));
        sheet.action("Cancel", false, false, sheet::dismiss);
        sheet.action(previous == null ? "Record" : "Save", true, false, () -> {
            Long cents = ui.readAmount(amount, false);
            if (cents == null) return;
            String description = note.getText().toString().trim();
            if (description.isEmpty()) description = title;
            if (save.test(Ledger.Entry.transfer(previous, description, chosen[0], cents, from[0], to[0]))) sheet.dismiss();
        });
        sheet.show();
        return sheet;
    }

    private static List<Ledger.Account> availableTo(Ledger ledger, Ledger.Account from) {
        List<Ledger.Account> accounts = new ArrayList<>();
        for (Ledger.Account account : ledger.accounts) if (Ledger.canTransfer(from, account)) accounts.add(account);
        return accounts;
    }
}
