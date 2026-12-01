package app.finaxce;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

final class LedgerStore {
    static final String KEY = "ledger.v1";
    static final Object LOCK = new Object();
    final SharedPreferences preferences;

    LedgerStore(Context context) {
        preferences = context.getSharedPreferences("finaxce", Context.MODE_PRIVATE);
    }

    Ledger load(LocalDate today) throws JSONException {
        String saved = preferences.getString(KEY, null);
        return saved == null ? Ledger.empty() : decode(new JSONObject(saved));
    }

    static Ledger decode(JSONObject root) throws JSONException {
        Map<String, Ledger.Account> accounts = new LinkedHashMap<>();
        Set<String> accountLabels = new HashSet<>();
        for (Ledger.Account account : Ledger.Account.DEFAULTS) {
            accounts.put(account.id, account);
            accountLabels.add(account.label.toLowerCase(Locale.ROOT));
        }
        JSONArray customAccounts = root.optJSONArray("accounts");
        for (int index = 0; customAccounts != null && index < customAccounts.length(); index++) {
            JSONObject row = customAccounts.getJSONObject(index);
            String id = row.getString("id");
            String label = label(row, "label", 48);
            if (accounts.containsKey(id) || !accountLabels.add(label.toLowerCase(Locale.ROOT))) {
                throw new JSONException("Duplicate account");
            }
            accounts.put(id, Ledger.Account.custom(id, label, Ledger.AccountKind.valueOf(row.getString("kind"))));
        }

        Map<String, Ledger.Category> categories = new LinkedHashMap<>();
        Set<String> categoryLabels = new HashSet<>();
        for (Ledger.Category category : Ledger.Category.DEFAULTS) {
            categories.put(category.id, category);
            categoryLabels.add(category.label.toLowerCase(Locale.ROOT));
        }
        JSONArray customCategories = root.optJSONArray("categories");
        for (int index = 0; customCategories != null && index < customCategories.length(); index++) {
            JSONObject row = customCategories.getJSONObject(index);
            String id = row.getString("id");
            String label = label(row, "label", 48);
            if (categories.containsKey(id) || !categoryLabels.add(label.toLowerCase(Locale.ROOT))) {
                throw new JSONException("Duplicate category");
            }
            categories.put(id, Ledger.Category.custom(id, label));
        }

        List<Ledger.Entry> entries = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        JSONArray rows = root.getJSONArray("entries");
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            if (row.optBoolean("demo", false)) continue;
            String id = row.getString("id");
            long cents = row.getLong("cents");
            Ledger.Account from = accounts.get(row.getString("account"));
            Ledger.Account to = row.has("destination") ? accounts.get(row.getString("destination")) : null;
            Ledger.Category category = row.has("category") ? categories.get(row.getString("category")) : null;
            if (!ids.add(id) || cents <= 0 || cents > 999999999L || from == null
                    || row.has("destination") && (to == null || category != null || !Ledger.canTransfer(from, to))
                    || to == null && (category == null
                    || from.kind == Ledger.AccountKind.RECEIVABLE && !category.income
                    || from.kind == Ledger.AccountKind.PAYABLE && category.income)) throw new JSONException("Invalid transaction");
            entries.add(new Ledger.Entry(id, label(row, "description", 90), LocalDate.parse(row.getString("date")),
                    cents, category, from, to));
        }
        JSONObject values = root.getJSONObject("limits");
        Map<String, Long> limits = new HashMap<>();
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            String[] parts = key.split("/", 2);
            long amount = values.getLong(key);
            if (parts.length != 2 || !categories.containsKey(parts[1]) || categories.get(parts[1]).income || amount < 0 || amount > 999999999L) {
                throw new JSONException("Invalid budget limit");
            }
            YearMonth.parse(parts[0]);
            if (amount > 0) limits.put(key, amount);
        }
        return new Ledger(entries, limits, new ArrayList<>(categories.values()), new ArrayList<>(accounts.values()),
                Ledger.Currency.valueOf(root.optString("currency", "PKR")));
    }

    private static String label(JSONObject row, String key, int maxLength) throws JSONException {
        String label = row.getString(key).trim();
        if (label.isEmpty() || label.length() > maxLength) throw new JSONException("Invalid " + key);
        return label;
    }

    Ledger update(LocalDate today, UnaryOperator<Ledger> change) throws JSONException, IOException {
        synchronized (LOCK) {
            Ledger updated = change.apply(load(today));
            if (!write(preferences.edit(), updated).commit()) throw new IOException("Could not commit ledger");
            return updated;
        }
    }

    static SharedPreferences.Editor write(SharedPreferences.Editor editor, Ledger ledger) throws JSONException {
        return editor.putString(KEY, encode(ledger).toString());
    }

    static JSONObject encode(Ledger ledger) throws JSONException {
        JSONArray rows = new JSONArray();
        for (Ledger.Entry entry : ledger.entries) {
            JSONObject row = new JSONObject()
                    .put("id", entry.id)
                    .put("description", entry.description)
                    .put("date", entry.date.toString())
                    .put("cents", entry.cents)
                    .put("account", entry.account.id);
            if (entry.isTransfer()) row.put("destination", entry.destination.id);
            else row.put("category", entry.category.id);
            rows.put(row);
        }
        JSONArray accounts = new JSONArray();
        for (Ledger.Account account : ledger.accounts) {
            if (Ledger.Account.DEFAULTS.contains(account)) continue;
            accounts.put(new JSONObject().put("id", account.id).put("label", account.label).put("kind", account.kind.name()));
        }
        JSONArray categories = new JSONArray();
        for (Ledger.Category category : ledger.categories) {
            if (Ledger.Category.DEFAULTS.contains(category)) continue;
            categories.put(new JSONObject().put("id", category.id).put("label", category.label));
        }
        return new JSONObject().put("entries", rows).put("limits", new JSONObject(ledger.limits))
                .put("accounts", accounts).put("categories", categories).put("currency", ledger.currency.name());
    }
}
