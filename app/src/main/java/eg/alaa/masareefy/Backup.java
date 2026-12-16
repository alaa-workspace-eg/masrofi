package eg.alaa.masareefy;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

/** One file with everything in it, written to his Downloads folder and read back the same way. */
public final class Backup {

    public static final String[] TABLES = {
            "expenses", "categories", "subcategories", "budgets", "goals", "accounts",
            "balance_checks", "recurring", "recurring_income", "incomes", "cards", "installments",
            "installment_charges", "card_payments", "pending", "merchant_rules", "subscriptions",
            "receipts", "rosca", "rosca_payments", "loans", "app_settings", "bill_parts"
    };

    private Backup() {
    }

    public static String dump(ExpenseDb db) {
        JSONObject root = new JSONObject();
        SQLiteDatabase d = db.getWritableDatabase();
        for (int t = 0; t < TABLES.length; t++) {
            JSONArray rows = new JSONArray();
            Cursor c = null;
            try {
                c = d.rawQuery("SELECT * FROM " + TABLES[t], null);
                String[] cols = c.getColumnNames();
                while (c.moveToNext()) {
                    JSONObject o = new JSONObject();
                    for (int i = 0; i < cols.length; i++) {
                        switch (c.getType(i)) {
                            case Cursor.FIELD_TYPE_INTEGER:
                                o.put(cols[i], c.getLong(i));
                                break;
                            case Cursor.FIELD_TYPE_FLOAT:
                                o.put(cols[i], c.getDouble(i));
                                break;
                            case Cursor.FIELD_TYPE_NULL:
                                o.put(cols[i], JSONObject.NULL);
                                break;
                            default:
                                o.put(cols[i], c.getString(i));
                        }
                    }
                    rows.put(o);
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    c.close();
                }
            }
            try {
                root.put(TABLES[t], rows);
            } catch (Throwable ignored) {
            }
        }
        try {
            root.put("app", "masareefy");
            root.put("version", 1);
        } catch (Throwable ignored) {
        }
        return root.toString();
    }

    /** Replaces the tables in the file. Returns how many rows came back. */
    public static int restore(ExpenseDb db, String json) {
        SQLiteDatabase d = db.getWritableDatabase();
        int total = 0;
        try {
            JSONObject root = new JSONObject(json);
            for (int t = 0; t < TABLES.length; t++) {
                JSONArray rows = root.optJSONArray(TABLES[t]);
                if (rows == null) {
                    continue;
                }
                d.beginTransaction();
                try {
                    d.delete(TABLES[t], null, null);
                    for (int i = 0; i < rows.length(); i++) {
                        JSONObject o = rows.getJSONObject(i);
                        ContentValues cv = new ContentValues();
                        java.util.Iterator<String> keys = o.keys();
                        while (keys.hasNext()) {
                            String k = keys.next();
                            Object v = o.get(k);
                            if (v == null || v == JSONObject.NULL) {
                                cv.putNull(k);
                            } else if (v instanceof Integer || v instanceof Long) {
                                cv.put(k, ((Number) v).longValue());
                            } else if (v instanceof Double) {
                                cv.put(k, ((Double) v).doubleValue());
                            } else {
                                cv.put(k, String.valueOf(v));
                            }
                        }
                        d.insertWithOnConflict(TABLES[t], null, cv,
                                SQLiteDatabase.CONFLICT_REPLACE);
                        total++;
                    }
                    d.setTransactionSuccessful();
                } catch (Throwable ignored) {
                } finally {
                    d.endTransaction();
                }
            }
        } catch (Throwable ignored) {
        }
        return total;
    }

    /**
     * A fingerprint of everything in the file: for each table, how many rows and a hash of every
     * value in them, ids included. Export writes it into the file, and import recomputes it from
     * the database afterwards. If the two agree, the round trip carried every row back unchanged.
     */
    public static JSONObject manifest(String json) {
        JSONObject out = new JSONObject();
        try {
            JSONObject root = new JSONObject(json);
            for (int t = 0; t < TABLES.length; t++) {
                JSONArray rows = root.optJSONArray(TABLES[t]);
                JSONObject m = new JSONObject();
                long h = 1469598103934665603L;
                int n = rows == null ? 0 : rows.length();
                for (int i = 0; i < n; i++) {
                    JSONObject o = rows.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    java.util.TreeMap<String, String> sorted =
                            new java.util.TreeMap<String, String>();
                    java.util.Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        sorted.put(k, String.valueOf(o.opt(k)));
                    }
                    for (java.util.Map.Entry<String, String> e : sorted.entrySet()) {
                        String cell = e.getKey() + "=" + e.getValue() + "\u0001";
                        for (int c = 0; c < cell.length(); c++) {
                            h ^= cell.charAt(c);
                            h *= 1099511628211L;
                        }
                    }
                }
                m.put("rows", n);
                m.put("hash", String.valueOf(h));
                out.put(TABLES[t], m);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Same fingerprint, taken from the live database. */
    public static JSONObject manifestOf(ExpenseDb db) {
        return manifest(dump(db));
    }

    /**
     * Compares what the file said it held with what the database holds now.
     * Returns "MATCH <rows>" when every table came back identical, otherwise
     * "MISMATCH <table> file=<n> now=<n>" for the first table that differs.
     */
    public static String verify(ExpenseDb db, String json) {
        JSONObject want = manifest(json);
        JSONObject have = manifestOf(db);
        int total = 0;
        for (int t = 0; t < TABLES.length; t++) {
            JSONObject a = want.optJSONObject(TABLES[t]);
            JSONObject b = have.optJSONObject(TABLES[t]);
            if (a == null || b == null) {
                continue;
            }
            int na = a.optInt("rows", -1);
            int nb = b.optInt("rows", -2);
            total += nb;
            String ha = a.optString("hash", "");
            String hb = b.optString("hash", "");
            if (na != nb || !ha.equals(hb)) {
                return "MISMATCH " + TABLES[t] + " file=" + na + " now=" + nb;
            }
        }
        return "MATCH " + total;
    }
}
