package app.finaxce;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

final class ReceiptInbox {
    static final String KEY = "jazzcash.receipts.v1";
    static final String DESCRIPTION = "JazzCash receipt";
    static final String ENTRY_PREFIX = "jazzcash-";

    private final LedgerStore store;

    enum Status { REVIEW, POSTED, HANDLED }

    static final class Item {
        final String key;
        final Status status;
        final Long cents;
        final LocalDate date;
        final JazzCashReceipt.Direction direction;
        final Ledger.Account account;
        final long added;

        Item(String key, Status status, Long cents, LocalDate date, JazzCashReceipt.Direction direction,
             Ledger.Account account, long added) {
            this.key = key;
            this.status = status;
            this.cents = cents;
            this.date = date;
            this.direction = direction;
            this.account = account;
            this.added = added;
        }

        String entryId() {
            return ENTRY_PREFIX + key;
        }

        Ledger.Entry entryIn(Ledger ledger) {
            for (Ledger.Entry entry : ledger.entries) {
                if (entry.id.equals(entryId())) return entry;
            }
            return null;
        }

        Ledger.Category category() {
            return direction == JazzCashReceipt.Direction.RECEIVED
                    ? Ledger.Category.OTHER_INCOME : Ledger.Category.OTHER;
        }
    }

    ReceiptInbox(Context context) {
        store = new LedgerStore(context);
    }

    Item accept(JazzCashReceipt receipt, String fingerprint, String accountId, boolean autoPost)
            throws IOException, JSONException {
        String key = hash(receipt.reference == null ? "image:" + fingerprint : "receipt:" + receipt.reference);
        synchronized (LedgerStore.LOCK) {
            Ledger ledger = store.load(LocalDate.now());
            if (ledger.currency != Ledger.Currency.PKR) return null;
            Ledger.Account selected = ledger.account(accountId);
            Ledger.Account account = selected == null || selected.kind != Ledger.AccountKind.CASH ? Ledger.Account.CASH : selected;
            JSONObject receipts = read();
            Item previous = item(receipts, key, ledger);
            boolean post = autoPost && receipt.canPost();
            if (previous != null && (previous.status != Status.REVIEW || !post)) return null;
            long added = previous == null ? System.currentTimeMillis() : previous.added;
            Item next = new Item(key, post ? Status.POSTED : Status.REVIEW, receipt.cents,
                    receipt.date, receipt.direction, account, added);

            if (post) {
                if (next.entryIn(ledger) != null) return null;
                Ledger.Entry entry = new Ledger.Entry(next.entryId(), DESCRIPTION, next.date,
                        next.cents, next.category(), next.account, null);
                ledger = ledger.withEntry(entry);
            }
            write(receipts, next, post ? ledger : null);
            return next;
        }
    }

    Item find(String key) throws JSONException {
        if (key == null || !key.matches("[0-9a-f]{64}")) return null;
        return item(read(), key, store.load(LocalDate.now()));
    }

    List<Item> pending(Ledger ledger) throws JSONException {
        JSONObject receipts = read();
        List<Item> result = new ArrayList<>();
        Iterator<String> keys = receipts.keys();
        while (keys.hasNext()) {
            Item current = item(receipts, keys.next(), ledger);
            if (current.status == Status.REVIEW || current.status == Status.POSTED && current.entryIn(ledger) != null) {
                result.add(current);
            }
        }
        Collections.sort(result, (left, right) -> Long.compare(right.added, left.added));
        return result;
    }

    Ledger complete(String key, Ledger.Entry entry) throws IOException, JSONException {
        synchronized (LedgerStore.LOCK) {
            JSONObject receipts = read();
            Ledger ledger = store.load(LocalDate.now());
            Item current = item(receipts, key, ledger);
            if (ledger.currency != Ledger.Currency.PKR) throw new IOException("JazzCash uses PKR");
            if (current == null || current.status == Status.HANDLED
                    || current.status == Status.POSTED && current.entryIn(ledger) == null) {
                throw new IOException("This receipt has already been handled");
            }
            Ledger.Entry finished = new Ledger.Entry(current.entryId(), entry.description, entry.date, entry.cents,
                    entry.category, entry.account, null);
            ledger = ledger.withEntry(finished);
            write(receipts, handled(current), ledger);
            return ledger;
        }
    }

    Ledger dismiss(String key) throws IOException, JSONException {
        synchronized (LedgerStore.LOCK) {
            JSONObject receipts = read();
            Ledger ledger = store.load(LocalDate.now());
            Item current = item(receipts, key, ledger);
            if (current == null || current.status == Status.HANDLED) return ledger;
            if (current.status == Status.POSTED) ledger = ledger.withoutEntry(current.entryId());
            write(receipts, handled(current), ledger);
            return ledger;
        }
    }

    private static Item handled(Item current) {
        return new Item(current.key, Status.HANDLED, null, null, null, current.account, current.added);
    }

    private JSONObject read() throws JSONException {
        return new JSONObject(store.preferences.getString(KEY, "{}"));
    }

    static Item item(JSONObject receipts, String key, Ledger ledger) throws JSONException {
        JSONObject item = receipts.optJSONObject(key);
        if (item == null) return null;
        Long amount = item.has("cents") ? item.getLong("cents") : null;
        LocalDate date = item.has("date") ? LocalDate.parse(item.getString("date")) : null;
        JazzCashReceipt.Direction direction = item.has("direction")
                ? JazzCashReceipt.Direction.valueOf(item.getString("direction")) : null;
        Ledger.Account account = ledger.account(item.getString("account"));
        if (account == null || account.kind != Ledger.AccountKind.CASH) account = Ledger.Account.CASH;
        return new Item(key, Status.valueOf(item.getString("status")), amount, date, direction, account, item.getLong("added"));
    }

    private void write(JSONObject receipts, Item item, Ledger ledger) throws IOException, JSONException {
        JSONObject row = new JSONObject().put("status", item.status.name()).put("account", item.account.id)
                .put("added", item.added);
        if (item.cents != null) row.put("cents", item.cents);
        if (item.date != null) row.put("date", item.date.toString());
        if (item.direction != null) row.put("direction", item.direction.name());
        receipts.put(item.key, row);
        SharedPreferences.Editor edit = store.preferences.edit().putString(KEY, receipts.toString());
        if (ledger != null) LedgerStore.write(edit, ledger);
        if (!edit.commit()) throw new IOException("Could not save receipt");
    }

    static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    static String hash(String value) {
        return hex(digest().digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            result[i * 2] = digits[(bytes[i] & 0xff) >>> 4];
            result[i * 2 + 1] = digits[bytes[i] & 0xf];
        }
        return new String(result);
    }
}
