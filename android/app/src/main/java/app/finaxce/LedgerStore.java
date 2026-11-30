package app.finaxce;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
        if (saved == null) return Ledger.sample(today);

        JSONObject root = new JSONObject(saved);
        List<Ledger.Entry> entries = new ArrayList<>();
        JSONArray rows = root.getJSONArray("entries");
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            entries.add(new Ledger.Entry(
                    row.getString("id"), row.getString("description"), LocalDate.parse(row.getString("date")),
                    row.getLong("cents"), Ledger.Category.valueOf(row.getString("category")),
                    Ledger.Account.valueOf(row.getString("account")), row.getBoolean("demo")));
        }
        JSONObject values = root.getJSONObject("limits");
        Map<String, Long> limits = new HashMap<>();
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            limits.put(key, values.getLong(key));
        }
        return new Ledger(entries, limits, root.getBoolean("demo"));
    }

    Ledger update(LocalDate today, UnaryOperator<Ledger> change) throws JSONException, IOException {
        synchronized (LOCK) {
            Ledger updated = change.apply(load(today));
            if (!write(preferences.edit(), updated).commit()) throw new IOException("Could not commit ledger");
            return updated;
        }
    }

    static SharedPreferences.Editor write(SharedPreferences.Editor editor, Ledger ledger) throws JSONException {
        JSONArray rows = new JSONArray();
        for (Ledger.Entry entry : ledger.entries) {
            rows.put(new JSONObject()
                    .put("id", entry.id)
                    .put("description", entry.description)
                    .put("date", entry.date.toString())
                    .put("cents", entry.cents)
                    .put("category", entry.category.name())
                    .put("account", entry.account.name())
                    .put("demo", entry.demo));
        }
        JSONObject root = new JSONObject()
                .put("entries", rows)
                .put("limits", new JSONObject(ledger.limits))
                .put("demo", ledger.demo);
        return editor.putString(KEY, root.toString());
    }
}
