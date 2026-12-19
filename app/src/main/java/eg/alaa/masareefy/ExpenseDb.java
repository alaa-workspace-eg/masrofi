package eg.alaa.masareefy;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class ExpenseDb extends SQLiteOpenHelper {

    private static final String NAME = "masareefy.db";
    private static final int VERSION = 24;

    // Keep this in sync with Expense.isMovement() and isNonIncomeCredit(). Plain income labelled «تحويلات» can still be income.
    private static final String NOT_MOVEMENT = " AND IFNULL(internal,0)=0 AND IFNULL(is_transfer,0)=0"
            + " AND IFNULL(kind,'') NOT IN ('transfer','card_payment','refund','loan_proceeds')";
    private static final String NOT_MOVEMENT_E = " AND IFNULL(e.internal,0)=0 AND IFNULL(e.is_transfer,0)=0"
            + " AND IFNULL(e.kind,'') NOT IN ('transfer','card_payment','refund','loan_proceeds')";

    /**
     * Every column the app reads or writes, in one place. A fresh install builds its tables from
     * the CREATE statements, and those drift: a column added to a query or an insert but not to
     * CREATE makes the write fail silently on a new phone while an upgraded phone works. So after
     * either path, whatever is missing here gets added. Table, column, definition.
     */
    private static final String[][] HEAL = {
            {"installments", "category", "TEXT"},
            {"installments", "auto_record", "INTEGER NOT NULL DEFAULT 1"},
            {"installments", "note", "TEXT"},
            {"installments", "remind_days", "INTEGER NOT NULL DEFAULT 3"},
            {"installments", "remaining_cents", "INTEGER NOT NULL DEFAULT -1"},
            {"categories", "essential", "INTEGER"},
            {"categories", "kind", "TEXT NOT NULL DEFAULT 'expense'"},
            {"expenses", "direction", "TEXT DEFAULT 'out'"},
            {"expenses", "is_transfer", "INTEGER NOT NULL DEFAULT 0"},
            {"expenses", "kind", "TEXT"},
            {"expenses", "pair_id", "INTEGER NOT NULL DEFAULT 0"},
            {"expenses", "internal", "INTEGER NOT NULL DEFAULT 0"},
            {"expenses", "account_mask", "TEXT"},
            {"expenses", "ledger_account_id", "INTEGER NOT NULL DEFAULT 0"},
            {"card_payments", "transfer_expense_id", "INTEGER NOT NULL DEFAULT 0"},
            {"expenses", "tag", "TEXT"},
            {"accounts", "mask", "TEXT"},
            {"accounts", "debit_card_tail", "TEXT"},
            {"accounts", "balance_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"accounts", "kind", "TEXT"},
            {"accounts", "limit_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"accounts", "provider", "TEXT"},
            {"accounts", "counted", "INTEGER NOT NULL DEFAULT 1"},
            {"pending", "card_type", "TEXT"},
            {"installments", "original_expense_id", "INTEGER NOT NULL DEFAULT 0"},
            {"installments", "stated_monthly", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "installment_monthly", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "installment_count", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "installment_due", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "fee_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"expenses", "transfer_fee_for", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "pattern_label", "TEXT"},
            {"pending", "payee", "TEXT"},
            {"pending", "counterparty_phone", "TEXT"},
            {"pending", "reference_no", "TEXT"},
            {"pending", "account_no", "TEXT"},
            {"pending", "balance_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "balance_mismatch", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "happened_at", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "kind", "TEXT"},
            {"pending", "direction", "TEXT"},
            {"pending", "has_time", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "wallet", "TEXT"},
            {"pending", "available_limit_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"pending", "subcategory", "TEXT"},
            {"pending", "needs_category", "INTEGER NOT NULL DEFAULT 0"},
            {"goals", "icon", "TEXT"},
            {"goals", "color", "INTEGER NOT NULL DEFAULT 0"},
            {"goals", "auto_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"goals", "auto_cycle", "TEXT"},
            {"goals", "account_id", "INTEGER NOT NULL DEFAULT 0"},
            {"cards", "start_day", "INTEGER NOT NULL DEFAULT 1"},
            {"cards", "account_id", "INTEGER NOT NULL DEFAULT 0"},
            {"loans", "paid_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"rosca", "payout_cents", "INTEGER NOT NULL DEFAULT 0"},
            {"rosca", "payout_at", "INTEGER NOT NULL DEFAULT 0"},
            {"rosca", "payout_received_at", "INTEGER NOT NULL DEFAULT 0"},
            {"rosca", "payout_method", "TEXT"},
            {"rosca", "payout_account_id", "INTEGER NOT NULL DEFAULT 0"},
            {"rosca", "payout_expense_id", "INTEGER NOT NULL DEFAULT 0"}
    };

    /** Adds any column from HEAL that the open database is missing. Safe to run every time. */
    private void healSchema(SQLiteDatabase db) {
        java.util.Map<String, java.util.Set<String>> seen =
                new java.util.HashMap<String, java.util.Set<String>>();
        for (int i = 0; i < HEAL.length; i++) {
            String table = HEAL[i][0];
            String column = HEAL[i][1];
            java.util.Set<String> cols = seen.get(table);
            if (cols == null) {
                cols = new java.util.HashSet<String>();
                try {
                    Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
                    while (c.moveToNext()) {
                        cols.add(c.getString(1));
                    }
                    c.close();
                } catch (Exception ignored) {
                }
                seen.put(table, cols);
            }
            if (cols.contains(column)) {
                continue;
            }
            try {
                db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + HEAL[i][2]);
                cols.add(column);
            } catch (Exception ignored) {
            }
        }
    }

    public ExpenseDb(Context c) {
        this(c, NAME);
    }

    ExpenseDb(Context c, String name) {
        super(c, name, null, VERSION);
    }

    java.util.Set<String> essentialCategories() {
        java.util.Set<String> names = new java.util.HashSet<String>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT name FROM categories WHERE essential=1", null)) {
            while (c.moveToNext()) names.add(c.getString(0));
        }
        return names;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createSubscriptions(db);
        createSubcategories(db);
        createBudgets(db);
        createGoals(db);
        createIncome(db);
        ensureIncomeCategories(db);
        db.execSQL("CREATE TABLE expenses ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "amount_cents INTEGER NOT NULL,"
                + "category TEXT NOT NULL,"
                + "method TEXT NOT NULL,"
                + "note TEXT,"
                + "created_at INTEGER NOT NULL,"
                + "source TEXT,"
                + "tag TEXT,"
                + "direction TEXT DEFAULT 'out')");
        db.execSQL("CREATE INDEX idx_exp_created ON expenses(created_at)");
        db.execSQL("CREATE TABLE IF NOT EXISTS recurring ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "amount_cents INTEGER NOT NULL,"
                + "day INTEGER NOT NULL DEFAULT 1,"
                + "direction TEXT NOT NULL DEFAULT 'out',"
                + "category TEXT,"
                + "method TEXT,"
                + "active INTEGER NOT NULL DEFAULT 1,"
                + "last_run TEXT)");
        db.execSQL("CREATE TABLE pending ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "amount_cents INTEGER NOT NULL,"
                + "merchant TEXT,"
                + "sender TEXT,"
                + "card_last4 TEXT,"
                + "method TEXT,"
                + "category TEXT,"
                + "raw_body TEXT,"
                + "source_hash TEXT UNIQUE,"
                + "received_at INTEGER NOT NULL)");
        createMerchantRules(db);
        createCards(db);
        createCategories(db);
        ensureReconcileCategory(db);
        ensureCategoryTree(db);
        // A fresh install needs the same columns the upgrade path adds, or the first bank SMS
        // would write to a column that does not exist.
        addPendingColumns(db);
        upgradeAccounts(db);
        upgradeCardKinds(db);
        upgradeAccountProvider(db);
        createExtraTables(db);
        createSmsSeen(db);
        healSchema(db);
        createBillParts(db);
    }

    private void createCards(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS cards ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "limit_cents INTEGER NOT NULL DEFAULT 0,"
                + "account_id INTEGER NOT NULL DEFAULT 0,"
                + "start_day INTEGER NOT NULL DEFAULT 1,"
                + "closing_day INTEGER NOT NULL DEFAULT 1,"
                + "due_day INTEGER NOT NULL DEFAULT 1,"
                + "active INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE IF NOT EXISTS installments ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "card_id INTEGER NOT NULL,"
                + "name TEXT NOT NULL,"
                + "total_cents INTEGER NOT NULL,"
                + "payments INTEGER NOT NULL DEFAULT 1,"
                + "first_due_at INTEGER NOT NULL,"
                + "remind_days INTEGER NOT NULL DEFAULT 3,"
                + "paid_through INTEGER NOT NULL DEFAULT 0,"
                + "active INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE IF NOT EXISTS seasonal_items ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "month INTEGER NOT NULL,"
                + "amount_cents INTEGER NOT NULL,"
                + "active INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE IF NOT EXISTS installment_charges ("
                + "installment_id INTEGER NOT NULL,"
                + "due_at INTEGER NOT NULL,"
                + "expense_id INTEGER,"
                + "PRIMARY KEY (installment_id, due_at))");
        db.execSQL("CREATE TABLE IF NOT EXISTS card_payments ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "card_id INTEGER NOT NULL,"
                + "amount_cents INTEGER NOT NULL,"
                + "paid_at INTEGER NOT NULL)");
    }

    private void createMerchantRules(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS merchant_rules ("
                + "merchant TEXT PRIMARY KEY,"
                + "category TEXT NOT NULL,"
                + "updated_at INTEGER NOT NULL)");
    }

    public String categoryForMerchant(String merchant) {
        if (merchant == null || merchant.trim().length() == 0) {
            return null;
        }
        Cursor c = getReadableDatabase().query("merchant_rules", new String[]{"category"},
                "merchant=?", new String[]{merchant.trim()}, null, null, null);
        String out = null;
        if (c.moveToFirst()) {
            out = c.getString(0);
        }
        c.close();
        return out;
    }

    public void rememberMerchant(String merchant, String category) {
        if (merchant == null || merchant.trim().length() == 0) {
            return;
        }
        if (category == null || category.trim().length() == 0) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("merchant", merchant.trim());
        cv.put("category", category);
        cv.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("merchant_rules", null, cv,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<String[]> merchantRules() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().query("merchant_rules",
                new String[]{"merchant", "category"}, null, null, null, null, "updated_at DESC");
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), c.getString(1)});
        }
        c.close();
        return out;
    }

    public void deleteMerchantRule(String merchant) {
        getWritableDatabase().delete("merchant_rules", "merchant=?", new String[]{merchant});
    }

    /** اكل was seeded without its hamza; the app writes أكل everywhere else. */
    private void fixHamza(SQLiteDatabase db) {
        String[] sql = {
                "UPDATE categories SET name='أكل' WHERE name='اكل'",
                "UPDATE expenses SET category='أكل' WHERE category='اكل'",
                "UPDATE subcategories SET parent='أكل' WHERE parent='اكل'",
                "UPDATE merchant_rules SET category='أكل' WHERE category='اكل'"
        };
        for (int i = 0; i < sql.length; i++) {
            try {
                db.execSQL(sql[i]);
            } catch (Exception ignored) {
                // A table an older build never had is not worth failing the upgrade for.
            }
        }
    }

    /** A visible home for the balance adjustment, so it is a category he can see and total. */
    private void ensureReconcileCategory(SQLiteDatabase db) {
        Cursor c = db.query("categories", new String[]{"_id"}, "name=?",
                new String[]{"تسوية"}, null, null, null);
        boolean have = c.moveToFirst();
        c.close();
        if (have) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("name", "تسوية");
        cv.put("icon", "\uD83D\uDD01");
        cv.put("color", 0xFF64D2C0);
        cv.put("builtin", Integer.valueOf(1));
        cv.put("kind", "income");
        cv.put("sort", Integer.valueOf(90));
        db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createCategories(db);
        }
        if (oldVersion < 4) {
            createMerchantRules(db);
        }
        ensureIncomeCategories(db);
        createSubcategories(db);
        createBudgets(db);
        createGoals(db);
        createIncome(db);
        ensureCategoryTree(db);
        if (oldVersion < 10) {
            addPendingColumns(db);
        }
        if (oldVersion < 11) {
            upgradeAccounts(db);
        }
        if (oldVersion < 12) {
            upgradeCardKinds(db);
        upgradeAccountProvider(db);
        }
        if (oldVersion < 13) {
            upgradePlanRemaining(db);
        }
        if (oldVersion < 15) {
            ensureReconcileCategory(db);
        }
        if (oldVersion < 16) {
            fixHamza(db);
        }
        if (oldVersion < 17) {
            upgradePaidThrough(db);
        }
        if (oldVersion < 7) {
            createSubscriptions(db);
            try {
                db.execSQL("ALTER TABLE installments ADD COLUMN category TEXT");
            } catch (Exception ignored) {
            }
            try {
                db.execSQL("ALTER TABLE installments ADD COLUMN auto_record INTEGER NOT NULL DEFAULT 1");
            } catch (Exception ignored) {
            }
            try {
                db.execSQL("ALTER TABLE installments ADD COLUMN note TEXT");
            } catch (Exception ignored) {
            }
        }
        if (oldVersion < 6) {
            try {
                db.execSQL("ALTER TABLE installments ADD COLUMN remind_days INTEGER NOT NULL DEFAULT 3");
            } catch (Exception ignored) {
            }
        }
        if (oldVersion < 5) {
            createCards(db);
            Cursor exists = db.query("categories", new String[]{"_id"}, "name=?",
                    new String[]{"أقساط"}, null, null, null);
            boolean have = exists.moveToFirst();
            exists.close();
            if (!have) {
                ContentValues cv = new ContentValues();
                cv.put("name", "أقساط");
                cv.put("icon", "\uD83D\uDCB3");
                cv.put("color", 0xFFE57373);
                cv.put("kind", "expense");
                db.insert("categories", null, cv);
            }
        }
        if (oldVersion < 3) {
            try {
                db.execSQL("ALTER TABLE expenses ADD COLUMN direction TEXT DEFAULT 'out'");
            } catch (Exception ignored) {
            }
            try {
                db.execSQL("ALTER TABLE categories ADD COLUMN kind TEXT NOT NULL DEFAULT 'expense'");
            } catch (Exception ignored) {
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS recurring ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL,"
                    + "amount_cents INTEGER NOT NULL,"
                    + "day INTEGER NOT NULL DEFAULT 1,"
                    + "direction TEXT NOT NULL DEFAULT 'out',"
                    + "category TEXT,"
                    + "method TEXT,"
                    + "active INTEGER NOT NULL DEFAULT 1,"
                    + "last_run TEXT)");
            String[][] income = {
                    {"راتب", "\uD83D\uDCB0"},
                    {"عمل حر", "\uD83D\uDCBB"},
                    {"استثمار", "\uD83D\uDCC8"},
                    {"هدية", "\uD83C\uDF81"},
                    {"دخل آخر", "\u2795"},
                {"مكافأة", "\uD83C\uDFC6"},
                {"بيع حاجة", "\uD83D\uDCE6"}
            };
            int[] incomeColors = {0xFF43D68B, 0xFF4FA8F5, 0xFFF4C21B, 0xFFF06292, 0xFF90A4AE};
            for (int i = 0; i < income.length; i++) {
                ContentValues cv = new ContentValues();
                cv.put("name", income[i][0]);
                cv.put("icon", income[i][1]);
                cv.put("color", Integer.valueOf(incomeColors[i]));
                cv.put("builtin", Integer.valueOf(1));
                cv.put("kind", "income");
                cv.put("sort", Integer.valueOf(i));
                db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            }
        }
        createExtraTables(db);
        createSmsSeen(db);
        healSchema(db);
        createBillParts(db);
    }

    private void createCategories(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS categories ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL UNIQUE,"
                + "icon TEXT,"
                + "color INTEGER,"
                + "builtin INTEGER NOT NULL DEFAULT 0,"
                + "kind TEXT NOT NULL DEFAULT 'expense',"
                + "sort INTEGER NOT NULL DEFAULT 0,"
                + "essential INTEGER)");
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM categories", null);
        int n = 0;
        if (c.moveToFirst()) {
            n = c.getInt(0);
        }
        c.close();
        if (n > 0) {
            return;
        }
        String[][] seed = {
                {"بقالة", "\uD83D\uDED2", "0"},
                {"أكل", "\uD83C\uDF54", "0"},
                {"مواصلات", "\uD83D\uDE8C", "0"},
                {"بنزين", "\u26FD", "0"},
                {"فواتير", "\uD83E\uDDFE", "0"},
                {"تسوق", "\uD83D\uDECD\uFE0F", "0"},
                {"ترفيه", "\uD83C\uDFAC", "0"},
                {"صحة", "\uD83E\uDE7A", "0"},
                {"تعليم", "\uD83C\uDF93", "0"},
                {"سفر", "\uD83E\uDDF3", "0"},
                {"اشتراكات", "\uD83D\uDCFA", "0"},
                {"عمل", "\uD83D\uDCBC", "0"},
                {"تحويلات", "\uD83D\uDD01", "0"},
                {"أخرى", "\u2699\uFE0F", "0"}
        };
        int[] colors = {
                0xFF43D68B, 0xFFFF8A65, 0xFF4FA8F5, 0xFFF4C21B, 0xFF64D2C0,
                0xFFB47CFF, 0xFFF06292, 0xFFE57373, 0xFF7986CB, 0xFF4DB6AC,
                0xFF9FA8DA, 0xFFA1887F, 0xFF81C784, 0xFF90A4AE
        };
        for (int i = 0; i < seed.length; i++) {
            ContentValues cv = new ContentValues();
            cv.put("name", seed[i][0]);
            cv.put("icon", seed[i][1]);
            cv.put("color", Integer.valueOf(colors[i]));
            cv.put("builtin", Integer.valueOf(1));
            cv.put("kind", "expense");
            cv.put("sort", Integer.valueOf(i));
            db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        }
        String[][] income = {
                {"راتب", "\uD83D\uDCB0"},
                {"عمل حر", "\uD83D\uDCBB"},
                {"استثمار", "\uD83D\uDCC8"},
                {"هدية", "\uD83C\uDF81"},
                {"دخل آخر", "\u2795"}
        };
        int[] incomeColors = {0xFF43D68B, 0xFF4FA8F5, 0xFFF4C21B, 0xFFF06292, 0xFF90A4AE};
        for (int i = 0; i < income.length; i++) {
            ContentValues cv = new ContentValues();
            cv.put("name", income[i][0]);
            cv.put("icon", income[i][1]);
            cv.put("color", Integer.valueOf(incomeColors[i]));
            cv.put("builtin", Integer.valueOf(1));
            cv.put("kind", "income");
            cv.put("sort", Integer.valueOf(i));
            db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    public List<Cat> categories() {
        return categories(null);
    }

    public List<Cat> categories(String kind) {
        List<Cat> out = new ArrayList<Cat>();
        String sel = kind == null ? null : "kind=?";
        String[] args = kind == null ? null : new String[]{kind};
        Cursor c = getReadableDatabase().query("categories", null, sel, args, null, null,
                "sort ASC, _id ASC");
        while (c.moveToNext()) {
            Cat k = new Cat();
            k.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            k.name = str(c, "name");
            k.icon = str(c, "icon");
            int ci = c.getColumnIndex("color");
            k.color = (ci < 0 || c.isNull(ci)) ? 0xFF90A4AE : c.getInt(ci);
            k.builtin = c.getInt(c.getColumnIndexOrThrow("builtin")) == 1;
            k.sort = c.getInt(c.getColumnIndexOrThrow("sort"));
            out.add(k);
        }
        c.close();
        return out;
    }

    public long insertCategory(String name, String icon, int color) {
        return insertCategory(name, icon, color, "expense");
    }

    public long insertCategory(String name, String icon, int color, String kind) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("kind", kind);
        cv.put("icon", icon);
        cv.put("color", Integer.valueOf(color));
        cv.put("builtin", Integer.valueOf(0));
        int max = 0;
        Cursor c = getReadableDatabase().rawQuery("SELECT IFNULL(MAX(sort),0) FROM categories", null);
        if (c.moveToFirst()) {
            max = c.getInt(0);
        }
        c.close();
        cv.put("sort", Integer.valueOf(max + 1));
        try {
            return getWritableDatabase().insertOrThrow("categories", null, cv);
        } catch (Exception e) {
            return -1L;
        }
    }

    public int updateCategory(long id, String name, String icon, int color) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("icon", icon);
        cv.put("color", Integer.valueOf(color));
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String[] key = {Long.toString(id)};
            String previous = null;
            if (key[0].equals(setting("transfer_fee_category_id", ""))) {
                try (Cursor c = db.query("categories", new String[]{"name"}, "_id=?", key, null, null, null)) {
                    if (c.moveToFirst()) previous = c.getString(0);
                }
            }
            int affected = db.update("categories", cv, "_id=?", key);
            if (affected > 0 && previous != null && !previous.equals(name)) {
                ContentValues label = new ContentValues();
                label.put("category", name);
                db.update("expenses", label, "kind='transfer_fee' AND category=?", new String[]{previous});
            }
            db.setTransactionSuccessful();
            return affected;
        } catch (Exception e) { return -1; }
        finally { db.endTransaction(); }
    }

    public void deleteCategory(long id) {
        getWritableDatabase().delete("categories", "_id=?", new String[]{String.valueOf(id)});
    }

    public long insertExpense(Expense e) {
        ContentValues cv = new ContentValues();
        cv.put("amount_cents", e.amountCents);
        cv.put("category", canonicalCategory(e.category));
        cv.put("method", e.method);
        cv.put("note", e.note == null ? "" : e.note);
        cv.put("created_at", e.createdAt);
        cv.put("source", e.source);
        cv.put("direction", e.direction == null ? "out" : e.direction);
        cv.put("is_transfer", e.isTransfer ? 1 : 0);
        cv.put("kind", e.kind);
        cv.put("pair_id", e.pairId);
        cv.put("internal", e.internal ? 1 : 0);
        cv.put("account_mask", e.accountMask == null ? "" : e.accountMask);
        cv.put("ledger_account_id", e.accountId);
        cv.put("tag", e.tag == null ? "" : e.tag);
        long id = getWritableDatabase().insert("expenses", null, cv);
        return id;
    }

    /**
     * The category row's own spelling, so «اكل» written by a parser or an old build still lands in
     * «أكل» and counts in the reports instead of falling out of every grouping.
     */
    private String canonicalCategory(String name) {
        if (name == null || name.trim().length() == 0) {
            return name;
        }
        String trimmed = name.trim();
        Cursor c = getReadableDatabase().query("categories", new String[]{"name"}, "name=?",
                new String[]{trimmed}, null, null, null);
        boolean have = c.moveToFirst();
        c.close();
        if (have) {
            return trimmed;
        }
        String want = foldName(trimmed);
        String found = null;
        Cursor k = getReadableDatabase().query("categories", new String[]{"name"}, null, null,
                null, null, null);
        while (k.moveToNext()) {
            String candidate = k.getString(0);
            if (candidate != null && foldName(candidate).equals(want)) {
                found = candidate;
                break;
            }
        }
        k.close();
        return found == null ? trimmed : found;
    }

    private static String foldName(String in) {
        return in.replace('\u0623', '\u0627').replace('\u0625', '\u0627')
                .replace('\u0622', '\u0627').replace('\u0629', '\u0647')
                .replace('\u0649', '\u064A').trim();
    }

    private static void createBillParts(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS bill_parts (expense_id INTEGER NOT NULL, "
                + "category TEXT NOT NULL, amount_cents INTEGER NOT NULL, PRIMARY KEY(expense_id,category))");
        db.execSQL("CREATE VIEW IF NOT EXISTS classified_expenses AS "
                + "SELECT e.created_at, e.direction, e.internal, e.is_transfer, e.kind, "
                + "COALESCE(b.category,e.category) AS category, "
                + "COALESCE(b.amount_cents,e.amount_cents) AS amount_cents "
                + "FROM expenses e LEFT JOIN bill_parts b ON b.expense_id=e._id");
    }

    long insertSplitExpense(Expense expense, java.util.Map<String, Long> parts) {
        if (expense.isMovement() || !"out".equals(expense.direction) || parts.size() < 2) {
            throw new IllegalArgumentException("not a split expense");
        }
        java.util.Map<String, Long> clean = new java.util.LinkedHashMap<>();
        long sum = 0;
        for (java.util.Map.Entry<String, Long> e : parts.entrySet()) {
            String name = canonicalCategory(e.getKey());
            long amount = e.getValue();
            if (name == null || name.isEmpty() || amount <= 0 || clean.containsKey(name)) {
                throw new IllegalArgumentException("invalid split item");
            }
            sum = Math.addExact(sum, amount);
            clean.put(name, amount);
        }
        if (sum != expense.amountCents) throw new IllegalArgumentException("split total does not match");
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            expense.category = clean.keySet().iterator().next();
            expense.kind = "split_bill";
            long id = insertExpense(expense);
            if (id <= 0) throw new android.database.SQLException("could not save expense");
            for (java.util.Map.Entry<String, Long> e : clean.entrySet()) {
                ContentValues cv = new ContentValues();
                cv.put("expense_id", id);
                cv.put("category", e.getKey());
                cv.put("amount_cents", e.getValue());
                db.insertOrThrow("bill_parts", null, cv);
            }
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    /** One expense by id, for a screen that opens a single transaction. */
    public Expense expenseById(long id) {
        return expenseById(getReadableDatabase(), id);
    }

    /**
     * Corrects a transaction he already saved: the amount, its category, his note, and the day it
     * is counted in. Nothing else about it changes, and the row keeps its id so links survive.
     */
    public boolean updateExpense(long id, long amountCents, String category, String note, long createdAt) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("amount_cents", amountCents);
        v.put("category", category == null ? "" : category);
        v.put("note", note == null ? "" : note);
        if (createdAt > 0) {
            v.put("created_at", createdAt);
        }
        return db.update("expenses", v, "_id=?", new String[]{Long.toString(id)}) > 0;
    }

    public void deleteExpense(long id) {
        SQLiteDatabase db = getWritableDatabase();
        String[] row = {Long.toString(id)};
        db.beginTransaction();
        try {
            Expense op = expenseById(db, id);
            if (op != null && "manual_transfer".equals(op.source) && op.pairId > 0) {
                Expense pair = expenseById(db, op.pairId);
                if (pair == null || pair.pairId != id || !"manual_transfer".equals(pair.source)) {
                    throw new android.database.SQLException("incomplete transfer pair");
                }
                try (Cursor fees = db.query("expenses", null, "transfer_fee_for=? OR transfer_fee_for=?",
                        new String[]{Long.toString(op.id), Long.toString(pair.id)}, null, null, null)) {
                    java.util.List<Expense> linked = new java.util.ArrayList<>();
                    while (fees.moveToNext()) linked.add(readExpense(fees));
                    for (Expense fee : linked) undoManualLeg(db, fee);
                }
                undoManualLeg(db, op);
                undoManualLeg(db, pair);
            } else if (op != null && "manual_transfer".equals(op.source) && "transfer_fee".equals(op.kind)) {
                undoManualLeg(db, op);
            } else {
                db.delete("bill_parts", "expense_id=?", row);
                db.delete("expenses", "_id=?", row);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    private Expense expenseById(SQLiteDatabase db, long id) {
        try (Cursor c = db.query("expenses", null, "_id=?", new String[]{Long.toString(id)},
                null, null, null)) { return c.moveToFirst() ? readExpense(c) : null; }
    }

    private void undoManualLeg(SQLiteDatabase db, Expense e) {
        Account a = account(e.accountId);
        if (a != null) {
            long change = "in".equals(e.direction) ? -e.amountCents : e.amountCents;
            setBalance(a.id, Math.addExact(a.balanceCents, change));
        }
        String[] id = {Long.toString(e.id)};
        db.delete("card_payments", "transfer_expense_id=?", id);
        db.delete("expenses", "_id=?", id);
    }

    /** Add an optional display name without changing the transfer's identity or accounting. */
    boolean nameInstantRecipient(long id, String name) {
        if (id <= 0 || name == null || name.trim().isEmpty() || name.length() > 80) return false;
        ContentValues value = new ContentValues();
        value.put("note", name.trim());
        return getWritableDatabase().update("expenses", value,
                "_id=? AND kind='instant_transfer_debit' AND direction='out' AND IFNULL(note,'')=''",
                new String[]{Long.toString(id)}) == 1;
    }

    public List<Expense> expensesSince(long from) {
        List<Expense> out = new ArrayList<Expense>();
        Cursor c = getReadableDatabase().query("expenses", null, "created_at>=?",
                new String[]{String.valueOf(from)}, null, null, "created_at DESC");
        while (c.moveToNext()) {
            out.add(readExpense(c));
        }
        c.close();
        return out;
    }

    public List<Expense> allExpenses() {
        List<Expense> out = new ArrayList<Expense>();
        Cursor c = getReadableDatabase().query("expenses", null, null, null, null, null, "created_at ASC");
        while (c.moveToNext()) {
            out.add(readExpense(c));
        }
        c.close();
        return out;
    }

    private Expense readExpense(Cursor c) {
        Expense e = new Expense();
        e.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        e.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
        e.category = str(c, "category");
        e.method = str(c, "method");
        e.note = str(c, "note");
        e.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        e.source = str(c, "source");
        e.direction = str(c, "direction");
        int iti = c.getColumnIndex("is_transfer");
        e.isTransfer = iti >= 0 && c.getInt(iti) == 1;
        e.kind = str(c, "kind");
        if ("split_bill".equals(e.kind)) {
            try (Cursor parts = getReadableDatabase().query("bill_parts", new String[]{"category", "amount_cents"},
                    "expense_id=?", new String[]{Long.toString(e.id)}, null, null, "rowid")) {
                while (parts.moveToNext()) e.parts.put(parts.getString(0), parts.getLong(1));
            }
        }
        int pii = c.getColumnIndex("pair_id");
        e.pairId = pii < 0 ? 0 : c.getLong(pii);
        int ini = c.getColumnIndex("internal");
        e.internal = ini >= 0 && c.getInt(ini) == 1;
        e.accountMask = str(c, "account_mask");
        int accountId = c.getColumnIndex("ledger_account_id");
        e.accountId = accountId < 0 ? 0L : c.getLong(accountId);
        if (e.direction.length() == 0) {
            e.direction = "out";
        }
        return e;
    }

    public long sumSince(long from) {
        return sumSince(from, "out");
    }

    public long sumSince(long from, String direction) {
        if ("out".equals(direction)) return netSpending(from, Long.MAX_VALUE);
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT IFNULL(SUM(amount_cents),0) FROM expenses WHERE created_at>=?"
                        + " AND direction=?" + NOT_MOVEMENT,
                new String[]{String.valueOf(from), direction});
        long v = 0L;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    /**
     * The other side of an internal transfer: opposite direction, different account, same amount
     * within an explicit tolerance, inside the window. Same account never pairs.
     */
    public List<Expense> transferCandidates(Expense e, long windowMs, long toleranceCents) {
        List<Expense> out = new ArrayList<Expense>();
        if (e == null || !e.isTransfer) {
            return out;
        }
        String want = "in".equals(e.direction) ? "out" : "in";
        List<Expense> all = expensesSince(e.createdAt - windowMs);
        for (int i = 0; i < all.size(); i++) {
            Expense o = all.get(i);
            if (o.id == e.id || !o.isTransfer || o.pairId > 0 || o.internal) {
                continue;
            }
            if (!want.equals(o.direction)) {
                continue;
            }
            if (Math.abs(o.createdAt - e.createdAt) > windowMs) {
                continue;
            }
            if (Math.abs(o.amountCents - e.amountCents) > toleranceCents) {
                continue;
            }
            String a = e.accountMask == null ? "" : e.accountMask.trim();
            String b = o.accountMask == null ? "" : o.accountMask.trim();
            if (a.length() == 0 || b.length() == 0 || a.equals(b)) {
                continue;
            }
            out.add(o);
        }
        return out;
    }

    private Account conversionAccount(PendingExpense p) {
        Account match = null;
        for (Account a : accountsFull()) {
            if (!a.isCredit() || a.mask == null || a.mask.isEmpty()) continue;
            if (!a.mask.equals(p.account) && !("cib".equals(a.provider) && p.cardLast4.matches("[0-9]{4}")
                    && a.mask.endsWith(p.cardLast4))) continue;
            if (match != null) return null;
            match = a;
        }
        return match;
    }

    private Card conversionCard(long accountId) {
        Card match = null;
        for (Card card : cards()) {
            if (card.accountId != accountId) continue;
            if (match != null) return null;
            match = card;
        }
        return match;
    }

    Expense conversionPurchase(PendingExpense p) {
        if (!InstallmentConversion.valid(p)) return null;
        Account account = conversionAccount(p);
        if (account == null || conversionCard(account.id) == null) return null;
        String merchant = InstallmentConversion.normalized(p.merchant);
        if (merchant.isEmpty()) return null;
        Expense match = null;
        java.util.Set<Long> linked = new java.util.HashSet<>();
        for (Installment inst : allInstallments()) if (inst.originalExpenseId > 0) linked.add(inst.originalExpenseId);
        for (Expense e : allExpenses()) {
            if (linked.contains(e.id) || e.isMovement() || !"out".equals(e.direction)
                    || e.amountCents != p.amountCents || e.createdAt > p.receivedAt
                    || (e.accountId != account.id && (e.accountId != 0 || !account.mask.equals(e.accountMask)))
                    || !merchant.equals(InstallmentConversion.normalized(e.note))) continue;
            if (match != null) return null;
            match = e;
        }
        return match;
    }

    boolean confirmConversion(PendingExpense reviewed, long expectedPurchase) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            for (PendingExpense p : pendingList()) {
                if (p.id != reviewed.id) continue;
                Expense purchase = conversionPurchase(p);
                if (purchase == null || purchase.id != expectedPurchase) return false;
                Account account = conversionAccount(p);
                Card card = account == null ? null : conversionCard(account.id);
                if (card == null) return false;
                long fee = InstallmentConversion.fee(p);
                Installment in = new Installment();
                in.cardId = card.id;
                in.name = p.merchant;
                in.totalCents = Math.addExact(p.amountCents, fee);
                in.payments = p.installmentCount;
                in.firstDueAt = p.installmentDue;
                in.category = purchase.category;
                in.autoRecord = false;
                in.originalExpenseId = purchase.id;
                in.statedMonthly = p.installmentMonthly;
                if (insertInstallment(in) <= 0) throw new android.database.SQLException("installment insert failed");
                if (fee > 0) {
                    Expense charge = new Expense();
                    charge.amountCents = fee;
                    charge.createdAt = p.receivedAt;
                    charge.category = feeCategory();
                    charge.note = "تكلفة التقسيط · " + p.merchant;
                    charge.method = purchase.method;
                    charge.source = "sms";
                    charge.kind = "installment_fee";
                    charge.accountId = account.id;
                    charge.accountMask = account.mask;
                    if (insertExpense(charge) <= 0) throw new android.database.SQLException("installment fee insert failed");
                }
                deletePending(p.id);
                sql.setTransactionSuccessful();
                return true;
            }
            return false;
        } finally { sql.endTransaction(); }
    }

    Account cashForWithdrawal() {
        Account cash = null;
        for (Account a : accountsFull()) {
            if (!"cash".equals(a.kind)) continue;
            if (cash != null) return null;
            cash = a;
        }
        return cash;
    }

    Expense confirmAtm(PendingExpense reviewed) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            for (PendingExpense p : pendingList()) {
                if (p.id != reviewed.id || !p.isAtm()) continue;
                Account bank = smsAccount(p), cash = cashForWithdrawal();
                if (bank == null || !"debit".equals(bank.kind) || cash == null || cash.id == bank.id) return null;
                long when = p.happenedAt > 0 ? p.happenedAt : p.receivedAt;
                long id = recordManualTransfer(bank.id, cash.id, p.amountCents, when,
                        "تحويلات", "سحب نقدي", "كاش");
                if (p.hasAccountBalance()) {
                    Account latest = account(bank.id);
                    insertBalanceCheck(bank.id, bank.mask, p.balanceCents, latest.balanceCents);
                }
                deletePending(p.id);
                sql.setTransactionSuccessful();
                return expenseById(sql, id);
            }
            return null;
        } finally { sql.endTransaction(); }
    }

    boolean confirmSettlement(SettlementPair reviewed) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            for (SettlementPair pair : SettlementPair.find(this, pendingList())) {
                if (reviewed.debit.id != pair.debit.id || reviewed.credit.id != pair.credit.id
                        || reviewed.from.id != pair.from.id || reviewed.to.id != pair.to.id) continue;
                recordManualTransfer(pair.from.id, pair.to.id, pair.debit.amountCents,
                        pair.debit.happenedAt, "تحويلات", "سداد كارت", "كارت");
                deletePending(pair.debit.id);
                deletePending(pair.credit.id);
                sql.setTransactionSuccessful();
                return true;
            }
            return false;
        } finally { sql.endTransaction(); }
    }

    /** One manual move, two linked ledger legs and two balance updates, all or nothing. */
    long recordManualTransfer(long from, long to, long cents, long when,
                              String category, String note, String method) {
        return recordManualTransfer(from, to, cents, 0, when, category, note, method);
    }

    long recordManualTransfer(long from, long to, long cents, long fee, long when,
                              String category, String note, String method) {
        if (from == to || cents <= 0 || fee < 0) throw new IllegalArgumentException("invalid transfer");
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            Account a = account(from), b = account(to);
            if (a == null || b == null || a.isAsset() || b.isAsset()) {
                throw new IllegalArgumentException("invalid account");
            }
            long left = Math.subtractExact(a.balanceCents, Math.addExact(cents, fee));
            long received = Math.addExact(b.balanceCents, cents);
            long first = insertManualLeg(a, cents, when, category, note, method, "out", "transfer");
            long second = insertManualLeg(b, cents, when, category, note, method, "in",
                    b.isCredit() ? "card_payment" : "transfer");
            if (first <= 0 || second <= 0) throw new android.database.SQLException("transfer insert failed");
            linkPair(first, second);
            if (fee > 0) {
                Expense movement = expenseById(sql, first);
                insertTransferFee(sql, movement, fee);
            }
            setBalance(from, left);
            setBalance(to, received);
            if (b.isCredit()) {
                try (Cursor c = sql.query("cards", new String[]{"_id"}, "active=1 AND account_id=?",
                        new String[]{Long.toString(to)}, null, null, "_id", "2")) {
                    if (c.getCount() == 1 && c.moveToFirst()) {
                        ContentValues pay = new ContentValues();
                        pay.put("card_id", c.getLong(0));
                        pay.put("amount_cents", cents);
                        pay.put("paid_at", when);
                        pay.put("transfer_expense_id", second);
                        sql.insertOrThrow("card_payments", null, pay);
                    }
                }
            }
            sql.setTransactionSuccessful();
            return first;
        } finally { sql.endTransaction(); }
    }

    /** Resolve by ID so a renamed fee category remains the default. */
    private String feeCategory() {
        SQLiteDatabase sql = getWritableDatabase();
        String saved = setting("transfer_fee_category_id", "0");
        try (Cursor c = sql.query("categories", new String[]{"name"}, "_id=? AND kind='expense'",
                new String[]{saved}, null, null, null)) {
            if (c.moveToFirst()) return c.getString(0);
        }
        String defaultName = "رسوم وبنك";
        long id = insertCategory(defaultName, "", 0xffa4481e);
        if (id <= 0) {
            try (Cursor c = sql.query("categories", new String[]{"_id"}, "name=? AND kind='expense'",
                    new String[]{defaultName}, null, null, null)) {
                if (c.moveToFirst()) id = c.getLong(0);
            }
        }
        if (id > 0) setSetting("transfer_fee_category_id", Long.toString(id));
        return defaultName;
    }

    private void insertTransferFee(SQLiteDatabase sql, Expense transfer, long cents) {
        Expense fee = new Expense();
        fee.amountCents = cents; fee.createdAt = transfer.createdAt;
        fee.accountId = transfer.accountId; fee.accountMask = transfer.accountMask;
        fee.category = feeCategory(); fee.method = transfer.method;
        fee.note = "رسوم التحويل"; fee.kind = "transfer_fee";
        fee.source = transfer.source;
        long id = insertExpense(fee);
        if (id <= 0) throw new android.database.SQLException("transfer fee insert failed");
        ContentValues link = new ContentValues();
        link.put("transfer_fee_for", transfer.id);
        sql.update("expenses", link, "_id=?", new String[]{Long.toString(id)});
    }

    /** Queue row posts once; principal and any explicit fee are saved together. */
    /** A receipt may omit its own wallet number. Never guess between two possible senders. */
    Account ownedWalletDestination(PendingExpense debit) {
        if (!"vodafone_wallet_debit".equals(debit.kind) || debit.counterpartyPhone.isEmpty()) return null;
        Account result = null;
        for (Account a : accountsFull()) {
            if (!"vodafonecash".equals(a.provider) && !"etisalatcash".equals(a.provider)) continue;
            if (!debit.counterpartyPhone.equals(VodafoneCashSms.phone(a.mask))) continue;
            if (result != null) return null;
            result = a;
        }
        return result;
    }

    boolean confirmWalletBalance(PendingExpense reviewed) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            for (PendingExpense p : pendingList()) {
                if (p.id != reviewed.id || !p.isWalletBalance()) continue;
                Account wallet = smsAccount(p);
                if (wallet == null) return false;
                insertBalanceCheck(wallet.id, wallet.mask, p.balanceCents, wallet.balanceCents);
                deletePending(p.id);
                sql.setTransactionSuccessful();
                return true;
            }
            return false;
        } finally { sql.endTransaction(); }
    }

    Expense confirmOwnedWallet(PendingExpense reviewed) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            for (PendingExpense p : pendingList()) {
                if (p.id != reviewed.id) continue;
                Account from = smsAccount(p), to = ownedWalletDestination(p);
                if (from == null || to == null || from.id == to.id) return null;
                long when = p.happenedAt > 0 ? p.happenedAt : p.receivedAt;
                long id = recordManualTransfer(from.id, to.id, p.amountCents, p.feeCents,
                        when, "تحويلات", "تحويل بين المحافظ", "محفظة");
                Account latest = account(from.id);
                insertBalanceCheck(from.id, from.mask, p.balanceCents, latest.balanceCents);
                deletePending(p.id);
                sql.setTransactionSuccessful();
                return expenseById(sql, id);
            }
            return null;
        } finally { sql.endTransaction(); }
    }

    boolean recordPending(PendingExpense p, Expense e) { return recordPending(p, e, null); }

    boolean recordPending(PendingExpense p, Expense e, CreditNature nature) {
        if (p.kind.startsWith("vodafone_wallet_")
                && (smsAccount(p) == null || ownedWalletDestination(p) != null)) return false;
        if (p.isAtm() || p.requiresPostingRule()) return false;
        if (p.requiresCreditNature() && nature == null) return false;
        if (nature != null && !p.requiresCreditNature() && !p.isOwnWalletCredit()) return false;
        if (p.isOwnWalletCredit() && nature == null) {
            e.kind = "transfer";
            e.category = "تحويلات";
            e.isTransfer = true;
            // The notice names the receiving wallet but not the other source account.
            // Apply the known leg only. Do not synthesize a second leg against this same wallet.
        }
        if (nature != null) {
            if (!"in".equals(e.direction)) return false;
            e.kind = nature.kind;
            e.category = nature.category;
            e.isTransfer = nature == CreditNature.OWN;
        }
        // A جمعية pot may arrive as a bank transfer, and a جمعية month may leave by one. The app
        // records both itself, so the bank message is matched to that row and the two stay one
        // transaction: the bank row keeps the money, the app-side row stops counting.
        long sameMoney = roscaRowForBank(e.amountCents, e.direction, e.accountId, e.createdAt);
        if (sameMoney > 0) {
            e.category = "in".equals(e.direction) ? "جمعية" : "أقساط";
        }
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            if (sql.delete("pending", "_id=?", new String[]{Long.toString(p.id)}) != 1) return false;
            e.id = insertExpense(e);
            if (e.id <= 0) throw new android.database.SQLException("pending insert failed");
            if (p.feeCents > 0 && "out".equals(e.direction) && ("transfer".equals(e.kind) || "instant_transfer_debit".equals(e.kind) || "vodafone_wallet_debit".equals(e.kind))) {
                insertTransferFee(sql, e, p.feeCents);
            }
            Reconcile.learnCardType(this, p);
            if ("credit".equals(p.cardType) && p.account != null) {
                Account linked = smsAccount(p);
                if (linked != null && linked.isCredit()) {
                    if ("card".equals(e.kind) && "out".equals(e.direction)) moveBalance(linked.id, -e.amountCents);
                    else if ("refund".equals(e.kind)) moveBalance(linked.id, e.amountCents);
                }
            }
            if (sameMoney > 0) {
                linkAsSameMoney(sameMoney, e.id);
                if ("in".equals(e.direction)) {
                    for (String[] row : roscaList()) {
                        if (Long.parseLong(row[8]) == e.amountCents
                                && Long.parseLong(row[10]) > 0) {
                            setRoscaPayoutExpense(Long.parseLong(row[0]), e.id);
                        }
                    }
                }
            }
            Reconcile.apply(this, p);
            Reconcile.applyLimit(this, p);
            sql.setTransactionSuccessful();
            return true;
        } finally { sql.endTransaction(); }
    }

    private long insertManualLeg(Account a, long cents, long when, String category,
                                 String note, String method, String direction, String kind) {
        Expense e = new Expense();
        e.accountId = a.id; e.accountMask = a.mask;
        e.amountCents = cents; e.createdAt = when;
        e.category = category; e.note = note; e.method = method;
        e.source = "manual_transfer"; e.direction = direction; e.kind = kind; e.isTransfer = true;
        return insertExpense(e);
    }

    void installStarterAccounts(List<Account> accounts) {
        SQLiteDatabase sql = getWritableDatabase();
        sql.beginTransaction();
        try {
            if (!"1".equals(setting("starter_accounts_checked", ""))) {
                if (accountsFull().isEmpty()) {
                    for (Account a : accounts) {
                        saveAccount(a);
                        if (a.id <= 0) throw new android.database.SQLException("starter account insert failed");
                    }
                }
                setSetting("starter_accounts_checked", "1");
            }
            sql.setTransactionSuccessful();
        } finally { sql.endTransaction(); }
    }

    /** Links the two sides so the ledger shows one move and neither side counts as income. */
    public void linkPair(long a, long b) {
        ContentValues one = new ContentValues();
        one.put("pair_id", b);
        one.put("internal", 1);
        getWritableDatabase().update("expenses", one, "_id=?", new String[]{String.valueOf(a)});
        ContentValues two = new ContentValues();
        two.put("pair_id", a);
        two.put("internal", 1);
        getWritableDatabase().update("expenses", two, "_id=?", new String[]{String.valueOf(b)});
    }

    /** Charges on a credit card minus the payments made to it: never the available limit. */
    /** Purchases charged on the card since the cycle opened, excluding payments and transfers. */
    /** Card purchases made inside one cycle: from the day it opened up to the day it closed. */
    public long creditPurchasesBetween(String mask, long from, long to) {
        StringBuilder sql = new StringBuilder(
                "SELECT IFNULL(SUM(amount_cents),0) FROM expenses WHERE created_at>=? AND created_at<?"
                        + " AND direction!='in' AND IFNULL(is_transfer,0)=0"
                        + " AND IFNULL(kind,'')<>'card_payment'"
                        + " AND IFNULL(source,'')<>'installment'");
        java.util.List<String> args = new java.util.ArrayList<String>();
        args.add(String.valueOf(from));
        args.add(String.valueOf(to));
        if (mask != null && mask.trim().length() > 0) {
            sql.append(" AND (account_mask=? OR IFNULL(account_mask,'')='')");
            args.add(mask.trim());
        }
        Cursor c = getReadableDatabase().rawQuery(sql.toString(),
                args.toArray(new String[args.size()]));
        long v = 0;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    public long creditPurchasesSince(String mask, long from) {
        StringBuilder sql = new StringBuilder(
                "SELECT IFNULL(SUM(amount_cents),0) FROM expenses WHERE created_at>=?"
                        + " AND direction!='in' AND IFNULL(is_transfer,0)=0"
                        + " AND IFNULL(kind,'')<>'card_payment'"
                        + " AND IFNULL(source,'')<>'installment'");
        java.util.List<String> args = new java.util.ArrayList<String>();
        args.add(String.valueOf(from));
        if (mask != null && mask.trim().length() > 0) {
            sql.append(" AND (account_mask=? OR IFNULL(account_mask,'')='')");
            args.add(mask.trim());
        }
        Cursor c = getReadableDatabase().rawQuery(sql.toString(),
                args.toArray(new String[args.size()]));
        long v = 0;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    /** The bank mask behind a credit card, so its figures can be compared with what the bank said. */
    public String creditMaskFor(long limitCents) {
        String fallback = "";
        Cursor c = null;
        try {
            c = getReadableDatabase().query("accounts", new String[]{"mask", "limit_cents"},
                    "kind='credit'", null, null, null, null);
            while (c.moveToNext()) {
                String mask = c.getString(0) == null ? "" : c.getString(0).trim();
                if (mask.length() == 0) {
                    continue;
                }
                if (fallback.length() == 0) {
                    fallback = mask;
                }
                if (c.getLong(1) == limitCents) {
                    return mask;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return fallback;
    }

    public long cardOutstanding(String mask) {
        if (mask == null || mask.trim().length() == 0) {
            return 0L;
        }
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT IFNULL(SUM(CASE WHEN IFNULL(is_transfer,0)=0 AND direction='out'"
                        + " THEN amount_cents WHEN IFNULL(is_transfer,0)=1 AND kind='card_payment'"
                        + " THEN -amount_cents ELSE 0 END),0) FROM expenses WHERE account_mask=?",
                new String[]{mask.trim()});
        long v = 0L;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    public int countSince(long from) {
        return countSince(from, "out");
    }

    public int countSince(long from, String direction) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM expenses WHERE created_at>=? AND direction=?" + NOT_MOVEMENT,
                new String[]{String.valueOf(from), direction});
        int v = 0;
        if (c.moveToFirst()) {
            v = c.getInt(0);
        }
        c.close();
        return v;
    }

    private static void createSmsSeen(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sms_seen (source_hash TEXT PRIMARY KEY, "
                + "received_at INTEGER NOT NULL, event_key TEXT, exact_key TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sms_seen_at ON sms_seen(received_at)");
    }

    /** Reserve and queue atomically. Keep fingerprints after a queue item is reviewed. */
    long captureSms(PendingExpense p, String eventKey, String exactKey) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long span = 5 * 60 * 1000L;
            String[] a = {p.sourceHash, Long.toString(p.receivedAt - span),
                    Long.toString(p.receivedAt + span), exactKey, eventKey};
            try (Cursor c = db.rawQuery("SELECT 1 FROM sms_seen WHERE source_hash=? OR "
                    + "(received_at BETWEEN ? AND ? AND (exact_key=? OR (event_key=? AND event_key<>''))) LIMIT 1", a)) {
                if (c.moveToFirst()) return -1;
            }
            long id = insertPending(p);
            if (id <= 0) return id;
            ContentValues row = new ContentValues();
            row.put("source_hash", p.sourceHash);
            row.put("received_at", p.receivedAt);
            row.put("event_key", eventKey);
            row.put("exact_key", exactKey);
            db.insertOrThrow("sms_seen", null, row);
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    /** Returns the new row id, or -1 when this message was already captured. */
    public long insertPending(PendingExpense p) {
        ContentValues cv = new ContentValues();
        cv.put("amount_cents", p.amountCents);
        cv.put("merchant", p.merchant);
        cv.put("sender", p.sender);
        cv.put("card_last4", p.cardLast4);
        cv.put("method", p.method);
        cv.put("category", p.category);
        cv.put("raw_body", p.rawBody);
        cv.put("source_hash", p.sourceHash);
        cv.put("received_at", p.receivedAt);
        cv.put("pattern_label", p.patternLabel);
        cv.put("payee", p.payee);
        cv.put("counterparty_phone", p.counterpartyPhone);
        cv.put("reference_no", p.reference);
        cv.put("account_no", p.account);
        cv.put("balance_cents", p.balanceCents);
        cv.put("balance_mismatch", p.balanceMismatch ? 1 : 0);
        cv.put("happened_at", p.happenedAt);
        cv.put("kind", p.kind);
        cv.put("direction", p.direction);
        cv.put("has_time", p.hasTime ? 1 : 0);
        cv.put("wallet", p.wallet);
        cv.put("available_limit_cents", p.availableLimitCents);
        cv.put("installment_monthly", p.installmentMonthly);
        cv.put("installment_count", p.installmentCount);
        cv.put("installment_due", p.installmentDue);
        cv.put("subcategory", p.subcategory);
        cv.put("needs_category", p.needsCategory ? 1 : 0);
        cv.put("card_type", p.cardType);
        cv.put("fee_cents", p.feeCents);
        return getWritableDatabase().insertWithOnConflict("pending", null, cv,
                SQLiteDatabase.CONFLICT_IGNORE);
    }

    public List<PendingExpense> pendingList() {
        List<PendingExpense> out = new ArrayList<PendingExpense>();
        Cursor c = getReadableDatabase().query("pending", null, null, null, null, null,
                "received_at DESC");
        while (c.moveToNext()) {
            PendingExpense p = new PendingExpense();
            p.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            p.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            p.merchant = str(c, "merchant");
            p.sender = str(c, "sender");
            p.cardLast4 = str(c, "card_last4");
            p.method = str(c, "method");
            p.category = str(c, "category");
            p.rawBody = str(c, "raw_body");
            p.receivedAt = c.getLong(c.getColumnIndexOrThrow("received_at"));
            p.patternLabel = str(c, "pattern_label");
            p.payee = str(c, "payee");
            p.counterpartyPhone = str(c, "counterparty_phone");
            p.reference = str(c, "reference_no");
            p.account = str(c, "account_no");
            int bci = c.getColumnIndex("balance_cents");
            p.balanceCents = bci < 0 ? 0 : c.getLong(bci);
            int bmi = c.getColumnIndex("balance_mismatch");
            p.balanceMismatch = bmi >= 0 && c.getInt(bmi) == 1;
            int hai = c.getColumnIndex("happened_at");
            p.happenedAt = hai < 0 ? 0 : c.getLong(hai);
            p.kind = str(c, "kind");
            String dir = str(c, "direction");
            p.direction = dir.length() == 0 ? "out" : dir;
            int hti = c.getColumnIndex("has_time");
            p.hasTime = hti >= 0 && c.getInt(hti) == 1;
            p.wallet = str(c, "wallet");
            int ali = c.getColumnIndex("available_limit_cents");
            p.availableLimitCents = ali < 0 ? 0 : c.getLong(ali);
            p.subcategory = str(c, "subcategory");
            int nci = c.getColumnIndex("needs_category");
            p.needsCategory = nci >= 0 && c.getInt(nci) == 1;
            p.cardType = str(c, "card_type");
            p.feeCents = c.getLong(c.getColumnIndexOrThrow("fee_cents"));
            p.installmentMonthly = c.getLong(c.getColumnIndexOrThrow("installment_monthly"));
            p.installmentCount = c.getInt(c.getColumnIndexOrThrow("installment_count"));
            p.installmentDue = c.getLong(c.getColumnIndexOrThrow("installment_due"));
            out.add(p);
        }
        c.close();
        return out;
    }

    public void setPendingKind(long id, String kind) {
        ContentValues cv = new ContentValues();
        cv.put("kind", kind);
        if ("card_payment".equals(kind)) {
            cv.put("category", "تحويلات");
        }
        getWritableDatabase().update("pending", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void deletePending(long id) {
        getWritableDatabase().delete("pending", "_id=?", new String[]{String.valueOf(id)});
    }

    public List<Recurring> recurringList() {
        List<Recurring> out = new ArrayList<Recurring>();
        Cursor c = getReadableDatabase().query("recurring", null, null, null, null, null,
                "direction DESC, day ASC, _id ASC");
        while (c.moveToNext()) {
            Recurring r = new Recurring();
            r.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            r.name = str(c, "name");
            r.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            r.day = c.getInt(c.getColumnIndexOrThrow("day"));
            r.direction = str(c, "direction");
            r.category = str(c, "category");
            r.method = str(c, "method");
            r.active = c.getInt(c.getColumnIndexOrThrow("active")) == 1;
            r.lastRun = str(c, "last_run");
            out.add(r);
        }
        c.close();
        return out;
    }

    /** Notes he has typed before, newest first, for the suggestion chips under the amount. */
    public List<String> recentNotes(int limit) {
        List<String> out = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT note FROM expenses WHERE note IS NOT NULL AND note <> '' "
                        + "GROUP BY note ORDER BY MAX(created_at) DESC LIMIT " + limit, null);
        try {
            while (c.moveToNext()) {
                String n = c.getString(0);
                if (n != null && n.trim().length() > 0) {
                    out.add(n.trim());
                }
            }
        } finally {
            c.close();
        }
        return out;
    }

    public long insertRecurring(Recurring r) {
        ContentValues cv = new ContentValues();
        cv.put("name", r.name);
        cv.put("amount_cents", r.amountCents);
        cv.put("day", r.day);
        cv.put("direction", r.direction);
        cv.put("category", r.category);
        cv.put("method", r.method);
        cv.put("active", Integer.valueOf(r.active ? 1 : 0));
        cv.put("last_run", r.lastRun);
        return getWritableDatabase().insert("recurring", null, cv);
    }

    public int updateRecurring(Recurring r) {
        ContentValues cv = new ContentValues();
        cv.put("name", r.name);
        cv.put("amount_cents", r.amountCents);
        cv.put("day", r.day);
        cv.put("direction", r.direction);
        cv.put("category", r.category);
        cv.put("method", r.method);
        cv.put("active", Integer.valueOf(r.active ? 1 : 0));
        return getWritableDatabase().update("recurring", cv, "_id=?",
                new String[]{String.valueOf(r.id)});
    }

    public void deleteRecurring(long id) {
        getWritableDatabase().delete("recurring", "_id=?", new String[]{String.valueOf(id)});
    }

    public void setRecurringLastRun(long id, String ym) {
        ContentValues cv = new ContentValues();
        cv.put("last_run", ym);
        getWritableDatabase().update("recurring", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public int pendingCount() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM pending", null);
        int v = 0;
        if (c.moveToFirst()) {
            v = c.getInt(0);
        }
        c.close();
        return v;
    }

    private static String str(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) {
            return "";
        }
        return c.getString(i);
    }

    /** A column that may be missing reads as zero rather than throwing at index -1. */
    private static long longAt(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) {
            return 0L;
        }
        return c.getLong(i);
    }

    // ---- credit cards and installments ----

    public List<Card> cards() {
        List<Card> out = new ArrayList<Card>();
        Cursor c = getReadableDatabase().query("cards", null, "active=1", null, null, null, "_id");
        while (c.moveToNext()) {
            Card k = new Card();
            k.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            k.name = c.getString(c.getColumnIndexOrThrow("name"));
            k.limitCents = c.getLong(c.getColumnIndexOrThrow("limit_cents"));
            k.accountId = c.getLong(c.getColumnIndexOrThrow("account_id"));
            k.startDay = c.getInt(c.getColumnIndexOrThrow("start_day"));
            k.closingDay = c.getInt(c.getColumnIndexOrThrow("closing_day"));
            k.dueDay = c.getInt(c.getColumnIndexOrThrow("due_day"));
            k.active = true;
            out.add(k);
        }
        c.close();
        return out;
    }

    public Card card(long id) {
        Cursor c = getReadableDatabase().query("cards", null, "_id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        Card k = null;
        if (c.moveToFirst()) {
            k = new Card();
            k.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            k.name = c.getString(c.getColumnIndexOrThrow("name"));
            k.limitCents = c.getLong(c.getColumnIndexOrThrow("limit_cents"));
            k.accountId = c.getLong(c.getColumnIndexOrThrow("account_id"));
            k.startDay = c.getInt(c.getColumnIndexOrThrow("start_day"));
            k.closingDay = c.getInt(c.getColumnIndexOrThrow("closing_day"));
            k.dueDay = c.getInt(c.getColumnIndexOrThrow("due_day"));
        }
        c.close();
        return k;
    }

    public long insertCard(Card k) {
        ContentValues cv = new ContentValues();
        cv.put("name", k.name);
        cv.put("limit_cents", k.limitCents);
        cv.put("account_id", k.accountId);
        cv.put("start_day", k.startDay);
        cv.put("closing_day", k.closingDay);
        cv.put("due_day", k.dueDay);
        cv.put("active", 1);
        return getWritableDatabase().insert("cards", null, cv);
    }

    public int updateCard(Card k) {
        ContentValues cv = new ContentValues();
        cv.put("name", k.name);
        cv.put("limit_cents", k.limitCents);
        cv.put("account_id", k.accountId);
        cv.put("start_day", k.startDay);
        cv.put("closing_day", k.closingDay);
        cv.put("due_day", k.dueDay);
        return getWritableDatabase().update("cards", cv, "_id=?", new String[]{String.valueOf(k.id)});
    }

    public void deleteCard(long id) {
        getWritableDatabase().delete("installments", "card_id=?", new String[]{String.valueOf(id)});
        getWritableDatabase().delete("card_payments", "card_id=?", new String[]{String.valueOf(id)});
        getWritableDatabase().delete("cards", "_id=?", new String[]{String.valueOf(id)});
    }

    public List<Installment> installments(long cardId) {
        List<Installment> out = new ArrayList<Installment>();
        Cursor c = getReadableDatabase().query("installments", null, "card_id=? AND active=1",
                new String[]{String.valueOf(cardId)}, null, null, "_id");
        while (c.moveToNext()) {
            out.add(readInstallment(c));
        }
        c.close();
        return out;
    }

    public List<Installment> allInstallments() {
        List<Installment> out = new ArrayList<Installment>();
        Cursor c = getReadableDatabase().query("installments", null, "active=1", null, null, null, "_id");
        while (c.moveToNext()) {
            out.add(readInstallment(c));
        }
        c.close();
        return out;
    }

    private Installment readInstallment(Cursor c) {
        Installment in = new Installment();
        in.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        in.cardId = c.getLong(c.getColumnIndexOrThrow("card_id"));
        in.name = c.getString(c.getColumnIndexOrThrow("name"));
        in.totalCents = c.getLong(c.getColumnIndexOrThrow("total_cents"));
        in.payments = c.getInt(c.getColumnIndexOrThrow("payments"));
        in.firstDueAt = c.getLong(c.getColumnIndexOrThrow("first_due_at"));
        int remindIdx = c.getColumnIndex("remind_days");
        in.remindDays = remindIdx >= 0 ? c.getInt(remindIdx) : 3;
        int catIdx = c.getColumnIndex("category");
        in.category = catIdx >= 0 && c.getString(catIdx) != null ? c.getString(catIdx) : "";
        int autoIdx = c.getColumnIndex("auto_record");
        in.autoRecord = autoIdx < 0 || c.getInt(autoIdx) != 0;
        int noteIdx = c.getColumnIndex("note");
        in.note = noteIdx >= 0 && c.getString(noteIdx) != null ? c.getString(noteIdx) : "";
        int remIdx = c.getColumnIndex("remaining_cents");
        in.remainingCents = remIdx < 0 ? -1 : c.getLong(remIdx);
        int paidIdx = c.getColumnIndex("paid_through");
        in.paidThrough = paidIdx < 0 ? 0 : c.getInt(paidIdx);
        in.originalExpenseId = c.getLong(c.getColumnIndexOrThrow("original_expense_id"));
        in.statedMonthly = c.getLong(c.getColumnIndexOrThrow("stated_monthly"));
        in.active = true;
        return in;
    }

    public long insertInstallment(Installment in) {
        ContentValues cv = new ContentValues();
        cv.put("card_id", in.cardId);
        cv.put("name", in.name);
        cv.put("total_cents", in.totalCents);
        cv.put("payments", in.payments);
        cv.put("first_due_at", in.firstDueAt);
        cv.put("remind_days", in.remindDays);
        cv.put("category", in.category);
        cv.put("auto_record", in.autoRecord ? 1 : 0);
        cv.put("remaining_cents", in.remainingCents);
        cv.put("paid_through", in.paidThrough);
        cv.put("original_expense_id", in.originalExpenseId);
        cv.put("stated_monthly", in.statedMonthly);
        cv.put("note", in.note);
        cv.put("active", 1);
        return getWritableDatabase().insert("installments", null, cv);
    }

    public void deleteInstallment(long id) {
        getWritableDatabase().delete("installment_charges", "installment_id=?",
                new String[]{String.valueOf(id)});
        getWritableDatabase().delete("installments", "_id=?", new String[]{String.valueOf(id)});
    }

    /** How many payments he has settled on a plan: moved by «سددت», not by the calendar. */
    public void setPaidThrough(long installmentId, int count) {
        ContentValues cv = new ContentValues();
        cv.put("paid_through", count);
        getWritableDatabase().update("installments", cv, "_id=?",
                new String[]{String.valueOf(installmentId)});
    }

    /** Only ever called when he records a payment; never seeded from a formula. */
    public void setRemaining(long installmentId, long cents) {
        ContentValues cv = new ContentValues();
        cv.put("remaining_cents", cents);
        getWritableDatabase().update("installments", cv, "_id=?",
                new String[]{String.valueOf(installmentId)});
    }

    /** A once-a-year cost: the name, the month it lands in, and what it takes. */
    public static class Seasonal {
        public long id;
        public String name = "";
        public int month = 1;
        public long amountCents;
    }

    public List<Seasonal> seasonalItems() {
        List<Seasonal> out = new ArrayList<Seasonal>();
        Cursor c = getReadableDatabase().query("seasonal_items", null, "active=1", null, null,
                null, "month, _id");
        while (c.moveToNext()) {
            Seasonal s = new Seasonal();
            s.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            s.name = c.getString(c.getColumnIndexOrThrow("name"));
            s.month = c.getInt(c.getColumnIndexOrThrow("month"));
            s.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            out.add(s);
        }
        c.close();
        return out;
    }

    public long insertSeasonal(Seasonal s) {
        ContentValues cv = new ContentValues();
        cv.put("name", s.name);
        cv.put("month", s.month);
        cv.put("amount_cents", s.amountCents);
        return getWritableDatabase().insert("seasonal_items", null, cv);
    }

    public void deleteSeasonal(long id) {
        getWritableDatabase().delete("seasonal_items", "_id=?", new String[]{String.valueOf(id)});
    }

    /** What the year's seasonal costs take out of every month when they are spread evenly. */
    public long seasonalMonthly() {
        long sum = 0;
        List<Seasonal> items = seasonalItems();
        for (int i = 0; i < items.size(); i++) {
            sum += items.get(i).amountCents;
        }
        return Math.round(sum / 12.0);
    }

    public boolean chargeExists(long installmentId, long dueAt) {
        Cursor c = getReadableDatabase().query("installment_charges", new String[]{"installment_id"},
                "installment_id=? AND due_at=?",
                new String[]{String.valueOf(installmentId), String.valueOf(dueAt)},
                null, null, null);
        boolean have = c.moveToFirst();
        c.close();
        return have;
    }

    public void insertCharge(long installmentId, long dueAt, long expenseId) {
        ContentValues cv = new ContentValues();
        cv.put("installment_id", installmentId);
        cv.put("due_at", dueAt);
        cv.put("expense_id", expenseId);
        getWritableDatabase().insertWithOnConflict("installment_charges", null, cv,
                SQLiteDatabase.CONFLICT_IGNORE);
    }

    public long insertCardPayment(long cardId, long amountCents, long paidAt) {
        ContentValues cv = new ContentValues();
        cv.put("card_id", cardId);
        cv.put("amount_cents", amountCents);
        cv.put("paid_at", paidAt);
        return getWritableDatabase().insert("card_payments", null, cv);
    }

    public long cardPaymentsSince(long cardId, long from) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(amount_cents),0) FROM card_payments WHERE card_id=? AND paid_at>=?",
                new String[]{String.valueOf(cardId), String.valueOf(from)});
        long sum = 0;
        if (c.moveToFirst()) {
            sum = c.getLong(0);
        }
        c.close();
        return sum;
    }

    /** Payments already recorded for one installment, newest first: {dueAt, amountCents}. */
    public List<long[]> installmentCharges(long installmentId) {
        List<long[]> out = new ArrayList<long[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT ch.due_at, COALESCE(e.amount_cents, 0) FROM installment_charges ch "
                        + "LEFT JOIN expenses e ON e._id = ch.expense_id "
                        + "WHERE ch.installment_id=? ORDER BY ch.due_at DESC",
                new String[]{String.valueOf(installmentId)});
        while (c.moveToNext()) {
            long amount = c.getLong(1);
            if (amount == 0) {
                Installment plan = installment(installmentId);
                if (plan != null && plan.originalExpenseId > 0) {
                    Calendar first = Calendar.getInstance();
                    first.setTimeInMillis(plan.firstDueAt);
                    first.add(Calendar.MONTH, Math.max(0, plan.payments - 1));
                    amount = first.getTimeInMillis() == c.getLong(0) ? Cards.lastPayment(plan) : Cards.monthly(plan);
                }
            }
            out.add(new long[]{c.getLong(0), amount});
        }
        c.close();
        return out;
    }

    public Installment installment(long id) {
        Cursor c = getReadableDatabase().query("installments", null, "_id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        Installment in = null;
        if (c.moveToFirst()) {
            in = readInstallment(c);
        }
        c.close();
        return in;
    }

    /** The income list ORA uses: راتب، عمل حر، هدية، استرجاع، كاش باك، استثمار، دخل آخر. */
    /**
     * الجمعية needs two homes: the monthly payment is an ordinary obligation, filed with «أقساط»,
     * and the pot he collects when his turn comes is ordinary income, filed under «جمعية». Both
     * are created here so a fresh install and an upgrade agree.
     */
    private void ensureRoscaCategories(SQLiteDatabase db) {
        ensureCategory(db, "أقساط", "\uD83D\uDCB3", 0xFFE57373, "expense", 90);
        ensureCategory(db, "جمعية", "\uD83E\uDD1D", 0xFF7E57C2, "income", 7);
    }

    private void ensureCategory(SQLiteDatabase db, String name, String icon, int color,
                                String kind, int sort) {
        try (Cursor c = db.query("categories", new String[]{"_id"}, "name=?",
                new String[]{name}, null, null, null)) {
            if (c.moveToNext()) {
                return;
            }
        } catch (Exception ignored) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("icon", icon);
        cv.put("color", color);
        cv.put("builtin", 1);
        cv.put("kind", kind);
        cv.put("sort", sort);
        db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void ensureIncomeCategories(SQLiteDatabase db) {
        String[][] income = {
                {"راتب", "\uD83D\uDCB0", "0"},
                {"عمل حر", "\uD83D\uDCBB", "1"},
                {"هدية", "\uD83C\uDF81", "2"},
                {"استرجاع", "\u21A9", "3"},
                {"كاش باك", "\uD83D\uDCB5", "4"},
                {"استثمار", "\uD83D\uDCC8", "5"},
                {"دخل آخر", "\u2795", "6"}
        };
        int[] colors = {0xFF43D68B, 0xFF4FA8F5, 0xFFF06292, 0xFF4DD0E1, 0xFFF4C21B,
                0xFF81C784, 0xFF90A4AE};
        for (int i = 0; i < income.length; i++) {
            try {
                Cursor c = db.query("categories", new String[]{"_id"}, "name=?",
                        new String[]{income[i][0]}, null, null, null);
                boolean have = c.moveToFirst();
                c.close();
                if (have) {
                    continue;
                }
                ContentValues cv = new ContentValues();
                cv.put("name", income[i][0]);
                cv.put("icon", income[i][1]);
                cv.put("color", Integer.valueOf(colors[i]));
                cv.put("builtin", Integer.valueOf(1));
                cv.put("kind", "income");
                cv.put("sort", Integer.valueOf(Integer.parseInt(income[i][2])));
                db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            } catch (Exception ignored) {
            }
        }
    }

    /** Pending rows gained the parsed bank fields in v10; older installs keep their rows. */
    private void upgradeAccounts(SQLiteDatabase db) {
        String[] adds = {
                "ALTER TABLE accounts ADD COLUMN mask TEXT",
                "ALTER TABLE accounts ADD COLUMN balance_cents INTEGER NOT NULL DEFAULT 0"
        };
        for (int i = 0; i < adds.length; i++) {
            try {
                db.execSQL(adds[i]);
            } catch (Exception ignored) {
            }
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS balance_checks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "account_id INTEGER NOT NULL DEFAULT 0,"
                + "mask TEXT,"
                + "sms_cents INTEGER NOT NULL,"
                + "app_cents INTEGER NOT NULL,"
                + "gap_cents INTEGER NOT NULL,"
                + "checked_at INTEGER NOT NULL,"
                + "resolved INTEGER NOT NULL DEFAULT 0)");
    }

    /** How many payments he settled by hand: added in v17. */
    private void upgradePaidThrough(SQLiteDatabase db) {
        try {
            db.execSQL("ALTER TABLE installments ADD COLUMN paid_through INTEGER NOT NULL DEFAULT 0");
        } catch (Exception ignored) {
        }
    }

    /** المتبقي on a plan: added after v12 shipped, so v12 installs need their own step. */
    private void upgradePlanRemaining(SQLiteDatabase db) {
        try {
            db.execSQL("ALTER TABLE installments ADD COLUMN remaining_cents INTEGER NOT NULL DEFAULT -1");
        } catch (Exception ignored) {
        }
    }

    /** Which bank or wallet an account belongs to: added for the three-step add flow. */
    private void upgradeAccountProvider(SQLiteDatabase db) {
        try {
            db.execSQL("ALTER TABLE accounts ADD COLUMN provider TEXT");
        } catch (Exception ignored) {
        }
        try {
            db.execSQL("ALTER TABLE accounts ADD COLUMN counted INTEGER NOT NULL DEFAULT 1");
        } catch (Exception ignored) {
        }
    }

    /** A debit card carries a balance, a credit card an available limit: both live on the account. */
    private void upgradeCardKinds(SQLiteDatabase db) {
        String[] adds = {
                "ALTER TABLE accounts ADD COLUMN kind TEXT",
                "ALTER TABLE accounts ADD COLUMN limit_cents INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE pending ADD COLUMN card_type TEXT",
                "ALTER TABLE expenses ADD COLUMN is_transfer INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE expenses ADD COLUMN kind TEXT",
                "ALTER TABLE expenses ADD COLUMN pair_id INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE expenses ADD COLUMN internal INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE expenses ADD COLUMN account_mask TEXT",
                "ALTER TABLE installments ADD COLUMN remaining_cents INTEGER NOT NULL DEFAULT -1"
        };
        for (int i = 0; i < adds.length; i++) {
            try {
                db.execSQL(adds[i]);
            } catch (Exception ignored) {
            }
        }
    }

    /** The names the old build put on the phone by itself. A leftover must match one exactly. */
    static final String[] STARTER_NAMES = {"نقدي", "فودافون كاش", "اتصالات كاش",
            "CIB ديبت", "CIB كريديت", "العربي ديبت"};

    /**
     * The placeholder accounts an old build seeded by itself and that he never touched.
     *
     * Every one of these has to hold before an account is even offered: the name is one of the six
     * the old build wrote, the balance is zero, it has no transaction against it, and nothing in
     * the queue points at it. An account he renamed, funded, used or imported is his, and never
     * appears here. Nothing is deleted by this method; it only says what matches.
     */
    public List<Account> starterLeftovers() {
        List<Account> out = new ArrayList<Account>();
        List<Expense> all = allExpenses();
        List<PendingExpense> waiting = pendingList();
        // Only accounts that were already on the phone before this build first ran can be a
        // leftover. Anything he made after that is his, even if it happens to share a name.
        long mine = firstRunMarker();
        for (Account a : accountsFull()) {
            if (a.balanceCents != 0 || a.countedCents() != 0 || a.createdAt >= mine) {
                continue;
            }
            boolean named = false;
            for (int i = 0; i < STARTER_NAMES.length; i++) {
                if (STARTER_NAMES[i].equals(a.name)) {
                    named = true;
                    break;
                }
            }
            if (!named) {
                continue;
            }
            boolean used = false;
            for (int i = 0; i < all.size(); i++) {
                Expense e = all.get(i);
                if (e.accountId == a.id) {
                    used = true;
                    break;
                }
                if (a.mask != null && a.mask.length() > 0 && a.mask.equals(e.accountMask)) {
                    used = true;
                    break;
                }
            }
            if (used) {
                continue;
            }
            for (int i = 0; i < waiting.size(); i++) {
                String mask = waiting.get(i).account;
                if (a.mask != null && a.mask.length() > 0 && a.mask.equals(mask)) {
                    used = true;
                    break;
                }
            }
            if (used) {
                continue;
            }
            out.add(a);
        }
        return out;
    }

    /** The moment this build first ran: everything older than it was already on the phone. */
    private long firstRunMarker() {
        String v = setting("first_run_marker", "");
        if (v != null && v.length() > 0) {
            try {
                return Long.parseLong(v);
            } catch (NumberFormatException ignored) {
            }
        }
        long now = System.currentTimeMillis();
        setSetting("first_run_marker", String.valueOf(now));
        return now;
    }

    /** Removes only what still passes the leftover test at this moment, and says how many went. */
    public int deleteStarterLeftovers() {
        List<Account> gone = starterLeftovers();
        SQLiteDatabase sql = getWritableDatabase();
        int n = 0;
        for (int i = 0; i < gone.size(); i++) {
            n += sql.delete("accounts", "_id=?", new String[]{String.valueOf(gone.get(i).id)});
        }
        return n;
    }

    public List<Account> accountsFull() {
        List<Account> out = new ArrayList<Account>();
        Cursor c = getReadableDatabase().query("accounts", null, null, null, null, null, "_id");
        while (c.moveToNext()) {
            Account a = new Account();
            a.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            a.name = str(c, "name");
            a.mask = str(c, "mask");
            a.debitCardTail = str(c, "debit_card_tail");
            int cai = c.getColumnIndex("created_at");
            a.createdAt = cai < 0 ? 0 : c.getLong(cai);
            int bi = c.getColumnIndex("balance_cents");
            a.balanceCents = bi < 0 ? 0 : c.getLong(bi);
            String kind = str(c, "kind");
            a.kind = kind.length() == 0 ? "debit" : kind;
            int li = c.getColumnIndex("limit_cents");
            a.limitCents = li < 0 ? 0 : c.getLong(li);
            int pi = c.getColumnIndex("provider");
            a.provider = pi < 0 ? "" : str(c, "provider");
            int ci = c.getColumnIndex("counted");
            a.counted = ci < 0 || c.getInt(ci) != 0;
            out.add(a);
        }
        c.close();
        return out;
    }

    /**
     * The cash inventories he has taken, one row per day. A count records what he saw; it never
     * moves a balance, so the day is kept as its own row and the difference stays his to decide.
     */
    private void createCashCounts(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS cash_counts ("
                + "day TEXT PRIMARY KEY,"
                + "expected_cents INTEGER NOT NULL,"
                + "counted_cents INTEGER NOT NULL,"
                + "taken_at INTEGER NOT NULL,"
                + "handled INTEGER NOT NULL DEFAULT 0)");
    }

    /** The inventory for one day as {expected, counted, takenAt, handled}, or null when there is none. */
    long[] cashCount(String day) {
        if (day == null || day.length() == 0) {
            return null;
        }
        long[] out = null;
        try (Cursor c = getReadableDatabase().query("cash_counts",
                new String[]{"expected_cents", "counted_cents", "taken_at", "handled"},
                "day=?", new String[]{day}, null, null, null)) {
            if (c.moveToNext()) {
                out = new long[]{c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3)};
            }
        }
        return out;
    }

    /** Records the count for a day. Counting the same day twice replaces it, never adds a second one. */
    void saveCashCount(String day, long expectedCents, long countedCents, long takenAt,
                       boolean handled) {
        ContentValues cv = new ContentValues();
        cv.put("day", day);
        cv.put("expected_cents", expectedCents);
        cv.put("counted_cents", countedCents);
        cv.put("taken_at", takenAt);
        cv.put("handled", handled ? 1 : 0);
        getWritableDatabase().insertWithOnConflict("cash_counts", null, cv,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Marks a day's difference as dealt with, so the count is not offered again. */
    void markCashCountHandled(String day) {
        ContentValues cv = new ContentValues();
        cv.put("handled", 1);
        getWritableDatabase().update("cash_counts", cv, "day=?", new String[]{day});
    }

    /**
     * Messages the app could not read, kept until he deals with them. The queue is its own store,
     * so nothing here depends on how a message was parsed or by what.
     */
    private void createUnreadable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS unreadable ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "sender TEXT,"
                + "body TEXT,"
                + "received_at INTEGER NOT NULL,"
                + "source_hash TEXT UNIQUE,"
                + "handled INTEGER NOT NULL DEFAULT 0)");
    }

    /** Adds one doubtful message. A message already in the queue is not added twice. */
    long saveUnreadable(String sender, String body, long receivedAt) {
        if (body == null || body.trim().length() == 0) {
            return 0L;
        }
        ContentValues cv = new ContentValues();
        cv.put("sender", sender == null ? "" : sender);
        cv.put("body", body);
        cv.put("received_at", receivedAt);
        cv.put("source_hash", Integer.toHexString((sender + "|" + body).hashCode())
                + "-" + receivedAt);
        cv.put("handled", 0);
        return getWritableDatabase().insertWithOnConflict("unreadable", null, cv,
                SQLiteDatabase.CONFLICT_IGNORE);
    }

    /** The doubtful messages still waiting, newest first. */
    public java.util.List<Unreadable> unreadable() {
        java.util.List<Unreadable> out = new java.util.ArrayList<Unreadable>();
        try (Cursor c = getReadableDatabase().query("unreadable",
                new String[]{"_id", "sender", "body", "received_at"},
                "handled=0", null, null, null, "received_at DESC")) {
            while (c.moveToNext()) {
                Unreadable u = new Unreadable();
                u.id = c.getLong(0);
                u.sender = c.isNull(1) ? "" : c.getString(1);
                u.body = c.isNull(2) ? "" : c.getString(2);
                u.receivedAt = c.getLong(3);
                out.add(u);
            }
        }
        return out;
    }

    int unreadableCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM unreadable WHERE handled=0", null)) {
            return c.moveToNext() ? c.getInt(0) : 0;
        }
    }

    /** Takes one out of the queue, whether he recorded it, dismissed it or dealt with it elsewhere. */
    void dismissUnreadable(long id) {
        ContentValues cv = new ContentValues();
        cv.put("handled", 1);
        getWritableDatabase().update("unreadable", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    /** When the first expense was recorded, or 0 on an app that has never been used. */
    long firstExpenseAt() {
        long out = 0L;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT MIN(created_at) FROM expenses", null)) {
            if (c.moveToNext() && !c.isNull(0)) {
                out = c.getLong(0);
            }
        }
        return out;
    }

    /** The accounts that hold money he can spend: banks, wallets and cash. No cards, no assets. */
    public List<Account> moneyAccounts() {
        List<Account> out = new ArrayList<Account>();
        for (Account a : accountsFull()) {
            if (!a.isAsset()) {
                out.add(a);
            }
        }
        return out;
    }

    /** Everything he owns but cannot spend: gold, a car, anything he values. */
    public List<Account> assets() {
        List<Account> out = new ArrayList<Account>();
        for (Account a : accountsFull()) {
            if (a.isAsset()) {
                out.add(a);
            }
        }
        return out;
    }

    public Account account(long id) {
        for (Account a : accountsFull()) {
            if (a.id == id) {
                return a;
            }
        }
        return null;
    }

    /** The account that owns this masked number, or null when nothing has claimed it yet. */
    public Account accountByMask(String mask) {
        if (mask == null || mask.trim().length() == 0) {
            return null;
        }
        String want = mask.replace(" ", "");
        for (Account a : accountsFull()) {
            if (a.mask != null && a.mask.replace(" ", "").equals(want)) {
                return a;
            }
        }
        return null;
    }

    Account smsAccount(PendingExpense p) {
        boolean cardAlias = "cib_atm_withdrawal".equals(p.kind);
        boolean vodafone = p.kind.startsWith("vodafone_wallet_");
        if (vodafone) {
            String number = p.account == null ? "" : p.account;
            Account result = null;
            for (Account a : accountsFull()) {
                if (a.isCredit() || a.isAsset() || !"vodafonecash".equals(a.provider)) continue;
                if (!number.isEmpty() && !number.equals(VodafoneCashSms.phone(a.mask))) continue;
                if (number.isEmpty() && "vodafone_wallet_credit".equals(p.kind)) continue;
                if (result != null) return null;
                result = a;
            }
            return result;
        }
        String tail = p.cardLast4;
        boolean tailKnown = tail != null && tail.matches("[0-9]{4}");
        if (p.account == null || p.account.trim().isEmpty()) {
            // A purchase names only the card's last four, never the masked number. An account that
            // already carries that tail, as its mask or as a card alias, is the answer, and only
            // when there is exactly one of them.
            if (!tailKnown) return null;
            Account byTail = null;
            int tailCount = 0;
            for (Account a : accountsFull()) {
                if (a.isAsset() || ("credit".equals(p.cardType) && !a.isCredit())
                        || ("debit".equals(p.cardType) && a.isCredit())) continue;
                String m = a.mask == null ? "" : a.mask.replace(" ", "");
                if (tail.equals(a.debitCardTail) || m.endsWith(tail)) {
                    byTail = a;
                    tailCount++;
                }
            }
            return tailCount == 1 ? byTail : null;
        }
        Account exact = null, suffix = null;
        int exactCount = 0, suffixCount = 0;
        for (Account a : accountsFull()) {
            if (a.isAsset() || ("credit".equals(p.cardType) && !a.isCredit())
                    || ("debit".equals(p.cardType) && a.isCredit())) continue;
            if (cardAlias) {
                if (tailKnown && tail.equals(a.debitCardTail)) {
                    exact = a; exactCount++;
                }
                continue;
            }
            String mask = a.mask == null ? "" : a.mask.replace(" ", "");
            if (mask.equals(p.account.replace(" ", ""))) { exact = a; exactCount++; }
            // The same card on the same account, whether the bank wrote the full mask or only the
            // tail: a CIB purchase used to be the only shape allowed to match this way.
            if (tailKnown && (tail.equals(a.debitCardTail) || mask.endsWith(tail))) {
                suffix = a;
                suffixCount++;
            }
        }
        if (exactCount > 0) return exactCount == 1 ? exact : null;
        return suffixCount == 1 ? suffix : null;
    }

    /**
     * Remembers which account a card's last four digits belong to.
     *
     * <p>A card tail is an alias, not a masked number: it goes on debit_card_tail so the real mask
     * the bank writes is left alone. An account that has no mask yet keeps the tail as its mask,
     * because that is the only number he will ever see for it.
     */
    public void attachCardTail(long accountId, String tail) {
        Account target = null;
        for (Account a : accountsFull()) {
            if (a.id == accountId) target = a;
        }
        if (target == null || tail == null || !tail.matches("[0-9]{4}")) return;
        ContentValues cv = new ContentValues();
        String mask = target.mask == null ? "" : target.mask.trim();
        if (mask.length() == 0) cv.put("mask", tail);
        else cv.put("debit_card_tail", tail);
        getWritableDatabase().update("accounts", cv, "_id=?", new String[]{String.valueOf(accountId)});
    }

    public void saveAccount(Account a) {
        ContentValues cv = new ContentValues();
        cv.put("name", a.name);
        cv.put("mask", a.mask == null ? "" : a.mask);
        cv.put("debit_card_tail", a.debitCardTail);
        cv.put("balance_cents", a.balanceCents);
        cv.put("kind", a.kind == null || a.kind.length() == 0 ? "debit" : a.kind);
        cv.put("limit_cents", a.limitCents);
        cv.put("provider", a.provider == null ? "" : a.provider);
        cv.put("counted", a.counted ? 1 : 0);
        if (a.id > 0) {
            getWritableDatabase().update("accounts", cv, "_id=?", new String[]{String.valueOf(a.id)});
        } else {
            cv.put("created_at", System.currentTimeMillis());
            a.id = getWritableDatabase().insert("accounts", null, cv);
        }
    }

    public void attachMask(long accountId, String mask) {
        ContentValues cv = new ContentValues();
        cv.put("mask", mask == null ? "" : mask);
        getWritableDatabase().update("accounts", cv, "_id=?", new String[]{String.valueOf(accountId)});
    }

    /** Moves the stored balance by one confirmed transaction. */
    public void moveBalance(long accountId, long deltaCents) {
        getWritableDatabase().execSQL(
                "UPDATE accounts SET balance_cents = balance_cents + ? WHERE _id = ?",
                new Object[]{Long.valueOf(deltaCents), Long.valueOf(accountId)});
    }

    int saveBankCardStatement(String mask, String tail, BankCardStatement statement, long receivedAt) {
        Account linked = null;
        for (Account a : accountsFull()) {
            if (!a.isCredit() || a.mask == null || a.mask.isEmpty()) continue;
            if (!a.mask.equals(mask) && !("cib".equals(a.provider) && tail.matches("[0-9]{4}")
                    && a.mask.endsWith(tail))) continue;
            if (linked != null) return SmsIngest.UNPARSED;
            linked = a;
        }
        if (linked == null) return SmsIngest.UNPARSED;
        SQLiteDatabase sql = getWritableDatabase();
        String key = "bank_card_statement_" + linked.id + "_" + statement.monthKey;
        sql.beginTransaction();
        try {
            String[] current = setting(key, "").split("\\|");
            String fields = statement.dueAt + "|" + statement.total + "|" + statement.minimum;
            if (current.length == 4 && (Long.parseLong(current[0]) > receivedAt
                    || (current[1] + "|" + current[2] + "|" + current[3]).equals(fields))) return SmsIngest.DUPLICATE;
            setSetting(key, receivedAt + "|" + fields);
            sql.setTransactionSuccessful();
            return SmsIngest.STORED;
        } finally { sql.endTransaction(); }
    }

    BankCardStatement cardStatement(Card card, Calendar closing) {
        if (card == null || card.accountId <= 0) return null;
        int month = BankCardStatement.key(closing);
        String[] data = setting("bank_card_statement_" + card.accountId + "_" + month, "").split("\\|");
        if (data.length != 4) return null;
        try { return new BankCardStatement(month, Long.parseLong(data[1]), Long.parseLong(data[2]), Long.parseLong(data[3])); }
        catch (NumberFormatException e) { return null; }
    }

    /** The bank's last available-credit snapshot, not the card limit or its balance. */
    void recordCardAvailable(long accountId, long cents, long eventAt) {
        String key = "credit_available_" + accountId;
        long at = -1;
        try { at = Long.parseLong(setting(key + "_at", "-1")); }
        catch (NumberFormatException ignored) { }
        if (eventAt < at) return;
        setSetting(key, Long.toString(cents));
        setSetting(key + "_at", Long.toString(eventAt));
    }

    long cardAvailable(long accountId, long fallback) {
        try { return Long.parseLong(setting("credit_available_" + accountId, "")); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    static final class CreditCheck {
        final long outstanding, recorded, difference;
        CreditCheck(long outstanding, long recorded) {
            this.outstanding = outstanding; this.recorded = recorded;
            this.difference = outstanding - recorded;
        }
    }

    CreditCheck creditCheck(Account a) {
        if (a == null || !a.isCredit() || a.limitCents <= 0 || a.mask == null || a.mask.isEmpty()) return null;
        long available = cardAvailable(a.id, -1);
        if (available < 0 || available > a.limitCents) return null;
        long at;
        try { at = Long.parseLong(setting("credit_available_" + a.id + "_at", "")); }
        catch (NumberFormatException e) { return null; }
        long recorded;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(CASE WHEN kind='card_payment' THEN -amount_cents"
                + " WHEN direction='out' AND IFNULL(is_transfer,0)=0 AND IFNULL(internal,0)=0"
                + " THEN amount_cents ELSE 0 END),0) FROM expenses WHERE created_at<=?"
                + " AND (ledger_account_id=? OR (IFNULL(ledger_account_id,0)=0 AND account_mask=?))",
                new String[]{Long.toString(at), Long.toString(a.id), a.mask})) {
            recorded = c.moveToFirst() ? Math.max(0, c.getLong(0)) : 0;
        }
        return new CreditCheck(a.limitCents - available, recorded);
    }

    public void setAccountKind(long accountId, String kind) {
        ContentValues cv = new ContentValues();
        cv.put("kind", kind);
        getWritableDatabase().update("accounts", cv, "_id=?", new String[]{String.valueOf(accountId)});
    }

    public void setBalance(long accountId, long cents) {
        ContentValues cv = new ContentValues();
        cv.put("balance_cents", cents);
        getWritableDatabase().update("accounts", cv, "_id=?", new String[]{String.valueOf(accountId)});
    }

    /** Both figures are frozen at check time so a later edit cannot rewrite the history. */
    public long insertBalanceCheck(long accountId, String mask, long smsCents, long appCents) {
        ContentValues cv = new ContentValues();
        cv.put("account_id", accountId);
        cv.put("mask", mask == null ? "" : mask);
        cv.put("sms_cents", smsCents);
        cv.put("app_cents", appCents);
        cv.put("gap_cents", appCents - smsCents);
        cv.put("checked_at", System.currentTimeMillis());
        return getWritableDatabase().insert("balance_checks", null, cv);
    }

    public List<BalanceCheck> balanceChecks(boolean onlyOpen) {
        List<BalanceCheck> out = new ArrayList<BalanceCheck>();
        Cursor c = getReadableDatabase().query("balance_checks", null,
                onlyOpen ? "resolved=0 AND gap_cents<>0" : null, null, null, null, "checked_at DESC");
        while (c.moveToNext()) {
            BalanceCheck b = new BalanceCheck();
            b.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            b.accountId = c.getLong(c.getColumnIndexOrThrow("account_id"));
            b.mask = str(c, "mask");
            b.smsCents = c.getLong(c.getColumnIndexOrThrow("sms_cents"));
            b.appCents = c.getLong(c.getColumnIndexOrThrow("app_cents"));
            b.gapCents = c.getLong(c.getColumnIndexOrThrow("gap_cents"));
            b.checkedAt = c.getLong(c.getColumnIndexOrThrow("checked_at"));
            b.resolved = c.getInt(c.getColumnIndexOrThrow("resolved")) == 1;
            out.add(b);
        }
        c.close();
        return out;
    }

    public void resolveBalanceCheck(long id) {
        ContentValues cv = new ContentValues();
        cv.put("resolved", 1);
        getWritableDatabase().update("balance_checks", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    /** Where the current gap started: everything after the last matching balance. */
    public long lastMatchingCheckAt(long accountId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT MAX(checked_at) FROM balance_checks WHERE account_id=? AND gap_cents=0",
                new String[]{String.valueOf(accountId)});
        long v = 0;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    private void addPendingColumns(SQLiteDatabase db) {
        String[] adds = {
                "ALTER TABLE pending ADD COLUMN pattern_label TEXT",
                "ALTER TABLE pending ADD COLUMN payee TEXT",
                "ALTER TABLE pending ADD COLUMN reference_no TEXT",
                "ALTER TABLE pending ADD COLUMN account_no TEXT",
                "ALTER TABLE pending ADD COLUMN balance_cents INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE pending ADD COLUMN happened_at INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE pending ADD COLUMN kind TEXT",
                "ALTER TABLE pending ADD COLUMN direction TEXT",
                "ALTER TABLE pending ADD COLUMN has_time INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE pending ADD COLUMN wallet TEXT",
                "ALTER TABLE pending ADD COLUMN available_limit_cents INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE pending ADD COLUMN subcategory TEXT",
                "ALTER TABLE pending ADD COLUMN needs_category INTEGER NOT NULL DEFAULT 0"
        };
        for (int i = 0; i < adds.length; i++) {
            try {
                db.execSQL(adds[i]);
            } catch (Exception ignored) {
            }
        }
    }

    /** Monthly spending after refunds; own-account movements never affect the cap. */
    public long budgetSpentSince(long since) {
        return netSpending(since, Long.MAX_VALUE);
    }

    private void createIncome(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS recurring_income ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "type TEXT,"
                + "amount_cents INTEGER NOT NULL,"
                + "cycle TEXT NOT NULL DEFAULT 'monthly',"
                + "start_at INTEGER NOT NULL DEFAULT 0,"
                + "charge_day INTEGER NOT NULL DEFAULT 1,"
                + "category TEXT,"
                + "account TEXT,"
                + "remind_on INTEGER NOT NULL DEFAULT 1,"
                + "remind_days INTEGER NOT NULL DEFAULT 1,"
                + "note TEXT,"
                + "active INTEGER NOT NULL DEFAULT 1,"
                + "created_at INTEGER NOT NULL)");
    }

    public List<Income> incomes() {
        List<Income> out = new ArrayList<Income>();
        Cursor c = getReadableDatabase().query("recurring_income", null, null, null, null, null, "_id");
        while (c.moveToNext()) {
            Income r = new Income();
            r.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            r.name = str(c, "name");
            r.type = str(c, "type");
            r.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            String cy = str(c, "cycle");
            r.cycle = cy.length() == 0 ? Plans.MONTHLY : cy;
            r.startAt = c.getLong(c.getColumnIndexOrThrow("start_at"));
            r.chargeDay = c.getInt(c.getColumnIndexOrThrow("charge_day"));
            r.category = str(c, "category");
            r.account = str(c, "account");
            r.remindOn = c.getInt(c.getColumnIndexOrThrow("remind_on")) == 1;
            r.remindDays = c.getInt(c.getColumnIndexOrThrow("remind_days"));
            r.note = str(c, "note");
            r.active = c.getInt(c.getColumnIndexOrThrow("active")) == 1;
            out.add(r);
        }
        c.close();
        return out;
    }

    public long insertIncome(Income r) {
        ContentValues cv = new ContentValues();
        cv.put("name", r.name);
        cv.put("type", r.type);
        cv.put("amount_cents", r.amountCents);
        cv.put("cycle", r.cycle);
        cv.put("start_at", r.startAt);
        cv.put("charge_day", r.chargeDay);
        cv.put("category", r.category);
        cv.put("account", r.account);
        cv.put("remind_on", r.remindOn ? 1 : 0);
        cv.put("remind_days", r.remindDays);
        cv.put("note", r.note);
        cv.put("active", r.active ? 1 : 0);
        cv.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("recurring_income", null, cv);
    }

    public void deleteIncome(long id) {
        getWritableDatabase().delete("recurring_income", "_id=?", new String[]{String.valueOf(id)});
    }

    /** Recurring income per month: the number the expected cash flow is built on. */
    public long monthlyRecurringIncome() {
        long total = 0;
        for (Income r : incomes()) {
            if (r.active) {
                total += r.monthly();
            }
        }
        return total;
    }

    private void createGoals(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS goals ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "target_cents INTEGER NOT NULL,"
                + "saved_cents INTEGER NOT NULL DEFAULT 0,"
                + "target_date INTEGER NOT NULL DEFAULT 0,"
                + "round_up INTEGER NOT NULL DEFAULT 0,"
                + "icon TEXT,"
                + "color INTEGER NOT NULL DEFAULT 0,"
                + "auto_cents INTEGER NOT NULL DEFAULT 0,"
                + "auto_cycle TEXT,"
                + "account_id INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS accounts ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "mask TEXT,"
                + "balance_cents INTEGER NOT NULL DEFAULT 0,"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS balance_checks ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "account_id INTEGER NOT NULL DEFAULT 0,"
                + "mask TEXT,"
                + "sms_cents INTEGER NOT NULL,"
                + "app_cents INTEGER NOT NULL,"
                + "gap_cents INTEGER NOT NULL,"
                + "checked_at INTEGER NOT NULL,"
                + "resolved INTEGER NOT NULL DEFAULT 0)");
        try {
            db.execSQL("ALTER TABLE goals ADD COLUMN icon TEXT");
            db.execSQL("ALTER TABLE goals ADD COLUMN color INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE goals ADD COLUMN auto_cents INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE goals ADD COLUMN auto_cycle TEXT");
            db.execSQL("ALTER TABLE goals ADD COLUMN account_id INTEGER NOT NULL DEFAULT 0");
        } catch (Exception ignored) {
        }
    }

    public List<Goal> goals() {
        List<Goal> out = new ArrayList<Goal>();
        Cursor c = getReadableDatabase().query("goals", null, null, null, null, null, "_id");
        while (c.moveToNext()) {
            Goal g = new Goal();
            // getColumnIndex returns -1 for a column that is not there, and reading at -1 throws.
            // The goals table has grown a column at a time, so an old row can be missing one.
            g.id = longAt(c, "_id");
            g.name = str(c, "name");
            g.targetCents = longAt(c, "target_cents");
            g.savedCents = longAt(c, "saved_cents");
            g.targetDate = longAt(c, "target_date");
            g.roundUp = longAt(c, "round_up") == 1;
            int ii = c.getColumnIndex("icon");
            g.icon = (ii < 0 || c.isNull(ii)) ? "" : c.getString(ii);
            int ci = c.getColumnIndex("color");
            g.color = ci < 0 ? 0 : c.getInt(ci);
            int ai = c.getColumnIndex("auto_cents");
            g.autoCents = ai < 0 ? 0 : c.getLong(ai);
            int bi = c.getColumnIndex("auto_cycle");
            g.autoCycle = (bi < 0 || c.isNull(bi)) ? "" : c.getString(bi);
            int ni = c.getColumnIndex("account_id");
            g.accountId = ni < 0 ? 0 : c.getLong(ni);
            out.add(g);
        }
        c.close();
        return out;
    }

    public long insertGoal(Goal g) {
        ContentValues cv = new ContentValues();
        cv.put("name", g.name);
        cv.put("target_cents", g.targetCents);
        cv.put("saved_cents", g.savedCents);
        cv.put("target_date", g.targetDate);
        cv.put("round_up", g.roundUp ? 1 : 0);
        cv.put("icon", g.icon == null ? "" : g.icon);
        cv.put("color", g.color);
        cv.put("auto_cents", g.autoCents);
        cv.put("auto_cycle", g.autoCycle == null ? "" : g.autoCycle);
        cv.put("account_id", g.accountId);
        cv.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("goals", null, cv);
    }

    public void addToGoal(long id, long cents) {
        getWritableDatabase().execSQL("UPDATE goals SET saved_cents = saved_cents + ? WHERE _id = ?",
                new Object[]{Long.valueOf(cents), Long.valueOf(id)});
    }

    public void deleteGoal(long id) {
        getWritableDatabase().delete("goals", "_id=?", new String[]{String.valueOf(id)});
    }

    public List<String[]> accounts() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().query("accounts", new String[]{"_id", "name"},
                null, null, null, null, "_id");
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), c.getString(1)});
        }
        c.close();
        return out;
    }

    public long insertAccount(String name) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("accounts", null, cv);
    }

    /**
     * Charges that already repeat in his own data: {name, category, avg cents, months}. The
     * اقتراحات ذكية tab proposes these as subscriptions instead of making him type them.
     */
    public List<String[]> recurringSuggestions() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT note, category, CAST(AVG(amount_cents) AS INTEGER) AS a, "
                        + "COUNT(DISTINCT strftime('%Y-%m', created_at/1000,'unixepoch','localtime')) AS m "
                        + "FROM expenses WHERE direction!='in' AND note IS NOT NULL " + NOT_MOVEMENT
                        + " AND length(trim(note))>2 GROUP BY lower(note) "
                        + "HAVING m>=2 AND COUNT(*)>=2 ORDER BY a DESC LIMIT 12", null);
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), c.getString(1),
                    String.valueOf(c.getLong(2)), String.valueOf(c.getInt(3))});
        }
        c.close();
        return out;
    }

    /** Biggest categories this month: {name, cents} pairs, largest first. */
    /**
     * His salary cycle: it starts on cycle_start_day and ends the day before it next month.
     * Everything the home screen calls a month is this, not the calendar month.
     */
    public long[] cycleBounds() {
        // One setting decides what «الشهر ده» means: his payday, or the 1st of the month.
        if (Payday.monthFromPayday(this)) {
            // Worked out in one place, the same way the «أموالك تكفيك الشهر» card reads it.
            return SpendToday.period(this, Payday.holidays(this), Calendar.getInstance());
        }
        int day = 1;
        try {
            day = Integer.parseInt(setting("cycle_start_day", "1").trim());
        } catch (Exception ignored) {
        }
        if (day < 1) {
            day = 1;
        }
        if (day > 28) {
            day = 28;
        }
        Calendar now = Calendar.getInstance();
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.set(Calendar.DAY_OF_MONTH, 1);
        if (now.get(Calendar.DAY_OF_MONTH) < day) {
            start.add(Calendar.MONTH, -1);
        }
        start.set(Calendar.DAY_OF_MONTH, day);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.MONTH, 1);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    /**
     * What the cycle still has in it, and what that leaves for each day still to come.
     * Returns {left, perDay, daysLeft}. A cycle already overspent reads as zero per day, never
     * as a negative allowance.
     */
    public long[] cycleSafeToSpend() {
        long[] b = cycleBounds();
        long in = actualSalaryBetween(b[0], Math.min(System.currentTimeMillis(), b[1] - 1));
        long out = sumBetween(b[0], b[1], "out");
        long left = in - out;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long dayMs = 24L * 60L * 60L * 1000L;
        long daysLeft = Math.max(1L, (b[1] - c.getTimeInMillis() + dayMs - 1) / dayMs);
        long perDay = left > 0 ? left / daysLeft : 0L;
        return new long[]{left, perDay, daysLeft};
    }

    /**
     * {entries, biggest day, spent} for the range. Same exclusions as sumBetween, so the
     * figures on التقارير agree with the total above them.
     */
    public long[] dayStats(long from, long to) {
        String[] args = new String[]{String.valueOf(from), String.valueOf(to)};
        long entries = 0L;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM expenses WHERE created_at>=? AND created_at<=?"
                        + " AND direction!='in'" + NOT_MOVEMENT, args);
        if (c.moveToFirst()) {
            entries = c.getLong(0);
        }
        c.close();
        long biggest = 0L;
        c = getReadableDatabase().rawQuery(
                "SELECT IFNULL(MAX(t),0) FROM (SELECT SUM(amount_cents) AS t FROM expenses"
                        + " WHERE created_at>=? AND created_at<=? AND direction!='in'"
                        + NOT_MOVEMENT
                        + " GROUP BY strftime('%Y-%m-%d', created_at/1000, 'unixepoch', 'localtime'))", args);
        if (c.moveToFirst()) {
            biggest = c.getLong(0);
        }
        c.close();
        return new long[]{entries, biggest, sumBetween(from, to, "out")};
    }

    long actualSalaryBetween(long from, long to) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(amount_cents),0) FROM expenses WHERE created_at>=? AND created_at<=?"
                        + " AND direction='in' AND source='sms' AND kind='salary'" + NOT_MOVEMENT,
                new String[]{Long.toString(from), Long.toString(to)})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    private long netSpending(long from, long to) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(CASE WHEN direction='in' AND kind='refund' THEN -amount_cents"
                + " WHEN direction='out' AND IFNULL(kind,'') NOT IN ('transfer','card_payment','refund','loan_proceeds')"
                + " THEN amount_cents ELSE 0 END),0) FROM expenses WHERE created_at>=? AND created_at<=?"
                + " AND IFNULL(is_transfer,0)=0 AND IFNULL(internal,0)=0",
                new String[]{Long.toString(from), Long.toString(to)})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    public long sumBetween(long from, long to, String direction) {
        if ("out".equals(direction)) return netSpending(from, to);
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT SUM(amount_cents) FROM expenses WHERE created_at>=? AND created_at<=?"
                        + " AND direction" + ("in".equals(direction) ? "='in'" : "!='in'")
                        + NOT_MOVEMENT,
                new String[]{String.valueOf(from), String.valueOf(to)});
        long v = 0L;
        if (c.moveToFirst() && !c.isNull(0)) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    public List<Expense> expensesBetween(long from, long to) {
        List<Expense> out = new ArrayList<Expense>();
        Cursor c = getReadableDatabase().query("expenses", null,
                "created_at>=? AND created_at<=?", new String[]{String.valueOf(from), String.valueOf(to)},
                null, null, "created_at DESC");
        while (c.moveToNext()) {
            out.add(readExpense(c));
        }
        c.close();
        return out;
    }

    public List<String[]> topCategoriesBetween(long from, long to, int limit) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT category, SUM(amount_cents) AS s FROM classified_expenses WHERE created_at>=?"
                        + " AND created_at<=? AND direction!='in' AND category IS NOT NULL" + NOT_MOVEMENT
                        + " GROUP BY category ORDER BY s DESC LIMIT " + Math.max(1, limit),
                new String[]{String.valueOf(from), String.valueOf(to)});
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        }
        c.close();
        return out;
    }

    public List<String[]> spendByDayBetween(long from, long to) {
        return bucket("strftime('%Y-%m-%d', created_at/1000, 'unixepoch', 'localtime')", from, to);
    }

    public List<String[]> spendByMonthBetween(long from, long to) {
        return bucket("strftime('%Y-%m', created_at/1000, 'unixepoch', 'localtime')", from, to);
    }

    private List<String[]> bucket(String key, long from, long to) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + key + " AS k, SUM(amount_cents) FROM expenses WHERE created_at>=?"
                        + " AND created_at<=? AND direction!='in'" + NOT_MOVEMENT + " GROUP BY k ORDER BY k ASC",
                new String[]{String.valueOf(from), String.valueOf(to)});
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        }
        c.close();
        return out;
    }

    /** Spending day by day since a timestamp, oldest first: [day, cents]. */
    public List<String[]> spendByDay(long since) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT strftime('%Y-%m-%d', created_at/1000, 'unixepoch', 'localtime') AS d,"
                        + " SUM(amount_cents) FROM expenses WHERE created_at>=? AND direction!='in'"
                        + NOT_MOVEMENT + " GROUP BY d ORDER BY d ASC", new String[]{String.valueOf(since)});
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        }
        c.close();
        return out;
    }

    /** Spending month by month since a timestamp, oldest first: [month, cents]. */
    public List<String[]> spendByMonth(long since) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT strftime('%Y-%m', created_at/1000, 'unixepoch', 'localtime') AS m,"
                        + " SUM(amount_cents) FROM expenses WHERE created_at>=? AND direction!='in'"
                        + NOT_MOVEMENT + " GROUP BY m ORDER BY m ASC", new String[]{String.valueOf(since)});
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        }
        c.close();
        return out;
    }

    public List<String[]> topCategories(long since, int limit) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT category, SUM(amount_cents) AS s FROM classified_expenses "
                        + "WHERE created_at>=? AND direction!='in' AND category IS NOT NULL "
                        + NOT_MOVEMENT + " GROUP BY category ORDER BY s DESC LIMIT " + Math.max(1, limit),
                new String[]{String.valueOf(since)});
        while (c.moveToNext()) {
            out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        }
        c.close();
        return out;
    }

    /** What he actually puts aside a month, from the last three months of his own data. */
    public long monthlySavingRate() {
        long since = System.currentTimeMillis() - 90L * 86400000L;
        long net = sumSince(since, "in") - sumSince(since, "out");
        if (net <= 0) {
            return 0;
        }
        return net / 3;
    }

    /** Distinct days he has recorded anything: the honest gate before scoring anything. */
    public int daysWithData() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(DISTINCT date(created_at/1000,'unixepoch','localtime')) FROM expenses", null);
        int out = 0;
        if (c.moveToFirst()) {
            out = c.getInt(0);
        }
        c.close();
        return out;
    }

    private void createBudgets(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS budgets ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "kind TEXT NOT NULL,"
                + "category TEXT,"
                + "amount_cents INTEGER NOT NULL,"
                + "active INTEGER NOT NULL DEFAULT 1)");
    }

    /** 0 when he has not set one: an unset budget is simply off. */
    public long monthlyBudget() {
        long out = 0;
        try {
            Cursor c = getReadableDatabase().query("budgets", new String[]{"amount_cents"},
                    "kind='month' AND active=1", null, null, null, "_id DESC");
            if (c.moveToFirst()) {
                out = c.getLong(0);
            }
            c.close();
        } catch (Exception ignored) {
        }
        return out;
    }

    public void setMonthlyBudget(long cents) {
        getWritableDatabase().delete("budgets", "kind='month'", null);
        if (cents > 0) {
            ContentValues cv = new ContentValues();
            cv.put("kind", "month");
            cv.put("amount_cents", cents);
            getWritableDatabase().insert("budgets", null, cv);
        }
    }

    public java.util.LinkedHashMap<String, Long> categoryBudgets() {
        java.util.LinkedHashMap<String, Long> out = new java.util.LinkedHashMap<String, Long>();
        Cursor c = getReadableDatabase().query("budgets", new String[]{"category", "amount_cents"},
                "kind='category' AND active=1", null, null, null, "_id");
        while (c.moveToNext()) {
            out.put(c.getString(0), Long.valueOf(c.getLong(1)));
        }
        c.close();
        return out;
    }

    public void setCategoryBudget(String category, long cents) {
        getWritableDatabase().delete("budgets", "kind='category' AND category=?",
                new String[]{category});
        if (cents > 0) {
            ContentValues cv = new ContentValues();
            cv.put("kind", "category");
            cv.put("category", category);
            cv.put("amount_cents", cents);
            getWritableDatabase().insert("budgets", null, cv);
        }
    }

    public void removeCategoryBudget(String category) {
        getWritableDatabase().delete("budgets", "kind='category' AND category=?",
                new String[]{category});
    }

    public long spentCategory(String category, long since) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(amount_cents),0) FROM classified_expenses "
                        + "WHERE category=? AND created_at>=? AND direction!='in'" + NOT_MOVEMENT,
                new String[]{category, String.valueOf(since)});
        long out = 0;
        if (c.moveToFirst()) {
            out = c.getLong(0);
        }
        c.close();
        return out;
    }

    private void createSubcategories(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS subcategories ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "category_id INTEGER NOT NULL,"
                + "name TEXT NOT NULL,"
                + "hidden INTEGER NOT NULL DEFAULT 0,"
                + "sort INTEGER NOT NULL DEFAULT 0)");
        try {
            db.execSQL("ALTER TABLE categories ADD COLUMN essential INTEGER");
        } catch (Exception ignored) {
        }
    }

    /** Seeds the subcategory tree and the essential/discretionary tag once, never overwriting his edits. */
    private void ensureCategoryTree(SQLiteDatabase db) {
        String[][] tree = {
                {"أكل", "أكل في المطعم", "توصيل أكل", "حلويات ومخبوزات", "كافيهات"},
                {"بقالة", "سوبرماركت", "بقالة أونلاين", "خضار وفاكهة", "لحوم ودواجن", "أسماك"},
                {"مواصلات", "تاكسي وتطبيقات", "مواصلات عامة", "جراج ورسوم طرق", "صيانة السيارة"},
                {"بنزين", "تموين وقود", "غسيل وزيت"},
                {"فواتير", "موبايل وإنترنت", "كهرباء ومياه وغاز", "تأمين", "إيجار", "دفع وتقسيط"},
                {"تسوق", "ملابس وأحذية", "إلكترونيات", "تسوق أونلاين", "شحن وتوصيل",
                        "أطفال ولعب", "أثاث ومنزل", "عناية وتجميل", "مجوهرات وإكسسوارات"},
                {"تعليم", "كورسات وتدريب", "مدرسة وجامعة", "كتب وأدوات"},
                {"صحة", "دكتور", "أدوية", "تحاليل", "أسنان", "نظارات"},
                {"ترفيه", "ألعاب", "سينما وعروض", "خروجات", "ملاهي وأطفال"},
                {"عمل", "مواصلات عمل", "أدوات عمل", "اشتراكات عمل"},
                {"اشتراكات", "برامج وتطبيقات", "استضافة ونطاقات", "أفلام ومسلسلات", "موسيقى", "كتب صوتية وإلكترونية"},
                {"سفر", "طيران", "فنادق وإقامة", "رحلات وجولات"},
                {"تحويلات", "تحويل لأهل", "تحويل لأصدقاء", "تحويل بين حسابين"},
                {"أخرى", "بدون تصنيف", "نثريات"},
                {"راتب", "مرتب أساسي", "بدل", "مكافأة"},
                {"عمل حر", "مشروع فريلانس", "عمولة"},
                {"هدية", "عيدية", "هدايا"},
                {"استرجاع", "مرتجع مشتريات", "استرداد مبلغ"},
                {"كاش باك", "كاش باك كارت", "نقاط"},
                {"استثمار", "أرباح أسهم", "عائد ودائع"},
                {"دخل آخر", "بيع مستعمل", "دخل متنوع"}
        };
        for (int i = 0; i < tree.length; i++) {
            long catId = categoryId(db, tree[i][0]);
            if (catId <= 0) {
                continue;
            }
            for (int k = 1; k < tree[i].length; k++) {
                try {
                    Cursor c = db.query("subcategories", new String[]{"_id"},
                            "category_id=? AND name=?",
                            new String[]{String.valueOf(catId), tree[i][k]}, null, null, null);
                    boolean have = c.moveToFirst();
                    c.close();
                    if (have) {
                        continue;
                    }
                    ContentValues cv = new ContentValues();
                    cv.put("category_id", catId);
                    cv.put("name", tree[i][k]);
                    cv.put("sort", Integer.valueOf(k - 1));
                    db.insert("subcategories", null, cv);
                } catch (Exception ignored) {
                }
            }
        }
        // ORA's defaults: what he cannot cut against what he can.
        String[][] essentials = {
                {"أكل", "0"}, {"بقالة", "1"}, {"مواصلات", "1"}, {"تسوق", "0"}, {"فواتير", "1"},
                {"بنزين", "1"}, {"تعليم", "1"}, {"صحة", "1"}, {"ترفيه", "0"}, {"عمل", "1"},
                {"اشتراكات", "0"}, {"سفر", "0"}
        };
        for (int i = 0; i < essentials.length; i++) {
            try {
                db.execSQL("UPDATE categories SET essential=? WHERE name=? AND essential IS NULL",
                        new Object[]{Integer.valueOf(Integer.parseInt(essentials[i][1])),
                                essentials[i][0]});
            } catch (Exception ignored) {
            }
        }
    }

    private long categoryId(SQLiteDatabase db, String name) {
        long id = 0;
        try {
            Cursor c = db.query("categories", new String[]{"_id"}, "name=?",
                    new String[]{name}, null, null, null);
            if (c.moveToFirst()) {
                id = c.getLong(0);
            }
            c.close();
        } catch (Exception ignored) {
        }
        return id;
    }

    /** Subcategories of one category, in order. */
    public List<String> subcategories(long categoryId) {
        List<String> out = new ArrayList<String>();
        Cursor c = getReadableDatabase().query("subcategories", new String[]{"name"},
                "category_id=? AND hidden=0", new String[]{String.valueOf(categoryId)},
                null, null, "sort ASC, _id ASC");
        while (c.moveToNext()) {
            out.add(c.getString(0));
        }
        c.close();
        return out;
    }

    public int subcategoryCount(long categoryId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM subcategories WHERE category_id=? AND hidden=0",
                new String[]{String.valueOf(categoryId)});
        int n = 0;
        if (c.moveToFirst()) {
            n = c.getInt(0);
        }
        c.close();
        return n;
    }

    public void addSubcategory(long categoryId, String name) {
        if (name == null || name.trim().length() == 0) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("category_id", categoryId);
        cv.put("name", name.trim());
        cv.put("sort", Integer.valueOf(subcategoryCount(categoryId)));
        getWritableDatabase().insert("subcategories", null, cv);
    }

    /** Spending split for the month: {essential, discretionary}. */
    public long[] essentialSplit(long since) {
        long[] out = new long[2];
        try {
            Cursor c = getReadableDatabase().rawQuery(
                    "SELECT COALESCE(SUM(e.amount_cents),0), "
                            + "COALESCE((SELECT essential FROM categories WHERE name=e.category), -1) "
                            + "FROM classified_expenses e WHERE e.created_at>=? AND e.direction!='in' "
                            + NOT_MOVEMENT_E + " GROUP BY 2",
                    new String[]{String.valueOf(since)});
            while (c.moveToNext()) {
                long sum = c.getLong(0);
                int tag = c.getInt(1);
                if (tag == 1) {
                    out[0] += sum;
                } else {
                    // A category the table does not know is not essential, but it is still spending:
                    // it belongs in كمالي rather than vanishing, so the two halves always add up.
                    out[1] += sum;
                }
            }
            c.close();
        } catch (Exception ignored) {
        }
        return out;
    }

    private void createSubscriptions(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS subscriptions ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "abbr TEXT,"
                + "category TEXT,"
                + "amount_cents INTEGER NOT NULL,"
                + "cycle TEXT NOT NULL DEFAULT 'monthly',"
                + "start_at INTEGER,"
                + "charge_day INTEGER NOT NULL DEFAULT 1,"
                + "account TEXT,"
                + "remind_on INTEGER NOT NULL DEFAULT 1,"
                + "remind_days INTEGER NOT NULL DEFAULT 3,"
                + "auto_record INTEGER NOT NULL DEFAULT 1,"
                + "note TEXT,"
                + "active INTEGER NOT NULL DEFAULT 1,"
                + "last_run TEXT)");
    }

    public List<Subscription> subscriptions() {
        List<Subscription> out = new ArrayList<Subscription>();
        Cursor c = getReadableDatabase().query("subscriptions", null, "active=1", null, null, null, "name");
        while (c.moveToNext()) {
            Subscription s = new Subscription();
            s.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            s.name = c.getString(c.getColumnIndexOrThrow("name"));
            s.abbr = str(c, "abbr");
            s.category = str(c, "category");
            s.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            s.cycle = str(c, "cycle").length() == 0 ? Plans.MONTHLY : str(c, "cycle");
            s.renewalAt = c.getLong(c.getColumnIndexOrThrow("start_at"));
            s.chargeDay = c.getInt(c.getColumnIndexOrThrow("charge_day"));
            s.account = str(c, "account");
            s.remindOn = c.getInt(c.getColumnIndexOrThrow("remind_on")) != 0;
            s.remindDays = c.getInt(c.getColumnIndexOrThrow("remind_days"));
            s.autoRecord = c.getInt(c.getColumnIndexOrThrow("auto_record")) != 0;
            s.note = str(c, "note");
            s.active = 1;
            out.add(s);
        }
        c.close();
        return out;
    }

    public Subscription subscription(long id) {
        Cursor c = getReadableDatabase().query("subscriptions", null, "_id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        Subscription s = null;
        if (c.moveToFirst()) {
            s = new Subscription();
            s.id = c.getLong(c.getColumnIndexOrThrow("_id"));
            s.name = c.getString(c.getColumnIndexOrThrow("name"));
            s.abbr = str(c, "abbr");
            s.category = str(c, "category");
            s.amountCents = c.getLong(c.getColumnIndexOrThrow("amount_cents"));
            s.cycle = str(c, "cycle");
            s.renewalAt = c.getLong(c.getColumnIndexOrThrow("start_at"));
            s.chargeDay = c.getInt(c.getColumnIndexOrThrow("charge_day"));
            s.account = str(c, "account");
            s.remindOn = c.getInt(c.getColumnIndexOrThrow("remind_on")) != 0;
            s.remindDays = c.getInt(c.getColumnIndexOrThrow("remind_days"));
            s.autoRecord = c.getInt(c.getColumnIndexOrThrow("auto_record")) != 0;
            s.note = str(c, "note");
        }
        c.close();
        return s;
    }

    public long insertSubscription(Subscription s) {
        ContentValues cv = new ContentValues();
        cv.put("name", s.name);
        cv.put("abbr", s.abbr);
        cv.put("category", s.category);
        cv.put("amount_cents", s.amountCents);
        cv.put("cycle", s.cycle);
        cv.put("start_at", s.renewalAt);
        cv.put("charge_day", s.chargeDay);
        cv.put("account", s.account);
        cv.put("remind_on", s.remindOn ? 1 : 0);
        cv.put("remind_days", s.remindDays);
        cv.put("auto_record", s.autoRecord ? 1 : 0);
        cv.put("note", s.note);
        cv.put("active", 1);
        return getWritableDatabase().insert("subscriptions", null, cv);
    }

    public void deleteSubscription(long id) {
        getWritableDatabase().delete("subscriptions", "_id=?", new String[]{String.valueOf(id)});
    }

    public void markSubscriptionRun(long id, String stamp) {
        ContentValues cv = new ContentValues();
        cv.put("last_run", stamp);
        getWritableDatabase().update("subscriptions", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public String subscriptionLastRun(long id) {
        Cursor c = getReadableDatabase().query("subscriptions", new String[]{"last_run"}, "_id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        String out = "";
        if (c.moveToFirst() && c.getString(0) != null) {
            out = c.getString(0);
        }
        c.close();
        return out;
    }
    // ---- صندوق الإيصالات، الجمعية، دفتر السلف، والإعدادات ----

    private void createExtraTables(SQLiteDatabase db) {
        createCashCounts(db);
        createUnreadable(db);
        ensureRoscaCategories(db);
        db.execSQL("CREATE TABLE IF NOT EXISTS receipts ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "expense_id INTEGER NOT NULL DEFAULT 0,"
                + "path TEXT,"
                + "note TEXT,"
                + "amount_cents INTEGER NOT NULL DEFAULT 0,"
                + "merchant TEXT,"
                + "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS rosca ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "monthly_cents INTEGER NOT NULL DEFAULT 0,"
                + "members INTEGER NOT NULL DEFAULT 1,"
                + "my_turn INTEGER NOT NULL DEFAULT 1,"
                + "start_at INTEGER NOT NULL DEFAULT 0,"
                + "note TEXT,"
                + "payout_cents INTEGER NOT NULL DEFAULT 0,"
                + "payout_at INTEGER NOT NULL DEFAULT 0,"
                + "payout_received_at INTEGER NOT NULL DEFAULT 0,"
                + "payout_method TEXT,"
                + "payout_account_id INTEGER NOT NULL DEFAULT 0,"
                + "payout_expense_id INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS rosca_payments ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "rosca_id INTEGER NOT NULL,"
                + "amount_cents INTEGER NOT NULL,"
                + "paid_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS loans ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "person TEXT NOT NULL,"
                + "direction TEXT NOT NULL DEFAULT 'out',"
                + "amount_cents INTEGER NOT NULL,"
                + "note TEXT,"
                + "created_at INTEGER NOT NULL,"
                + "due_at INTEGER NOT NULL DEFAULT 0,"
                + "settled_at INTEGER NOT NULL DEFAULT 0,"
                + "paid_cents INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS app_settings ("
                + "k TEXT PRIMARY KEY,"
                + "v TEXT)");
    }

    public String setting(String key, String fallback) {
        Cursor c = getReadableDatabase().query("app_settings", new String[]{"v"}, "k=?",
                new String[]{key}, null, null, null);
        String out = fallback;
        if (c.moveToFirst() && c.getString(0) != null) {
            out = c.getString(0);
        }
        c.close();
        return out;
    }

    public void setSetting(String key, String value) {
        ContentValues cv = new ContentValues();
        cv.put("k", key);
        cv.put("v", value);
        getWritableDatabase().insertWithOnConflict("app_settings", null, cv,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    public long insertReceipt(long expenseId, String path, String note, long amountCents,
                              String merchant, long createdAt) {
        ContentValues cv = new ContentValues();
        cv.put("expense_id", expenseId);
        cv.put("path", path);
        cv.put("note", note);
        cv.put("amount_cents", amountCents);
        cv.put("merchant", merchant);
        cv.put("created_at", createdAt);
        return getWritableDatabase().insert("receipts", null, cv);
    }

    /** id, path, note, amount, merchant, created_at */
    public List<String[]> receipts() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().query("receipts", null, null, null, null, null,
                "created_at DESC");
        while (c.moveToNext()) {
            out.add(new String[]{String.valueOf(c.getLong(c.getColumnIndexOrThrow("_id"))),
                    str(c, "path"), str(c, "note"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("amount_cents"))),
                    str(c, "merchant"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("created_at")))});
        }
        c.close();
        return out;
    }

    /** What he can correct on a receipt after saving it: the place, the amount and the note. */
    public void updateReceipt(long id, String note, long amountCents, String merchant) {
        ContentValues cv = new ContentValues();
        cv.put("note", note);
        cv.put("amount_cents", amountCents);
        cv.put("merchant", merchant);
        getWritableDatabase().update("receipts", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void deleteReceipt(long id) {
        getWritableDatabase().delete("receipts", "_id=?", new String[]{String.valueOf(id)});
    }

    public long insertRosca(String name, long monthlyCents, int members, int myTurn,
                            long startAt, String note) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("monthly_cents", monthlyCents);
        cv.put("members", members);
        cv.put("my_turn", myTurn);
        cv.put("start_at", startAt);
        cv.put("note", note);
        return getWritableDatabase().insert("rosca", null, cv);
    }

    /**
     * id, name, monthly, members, my_turn, start_at, note, paid,
     * payout_cents, payout_at, payout_received_at, payout_method, payout_account_id
     */
    public List<String[]> roscaList() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().query("rosca", null, null, null, null, null, "_id");
        while (c.moveToNext()) {
            long id = c.getLong(c.getColumnIndexOrThrow("_id"));
            out.add(new String[]{String.valueOf(id), str(c, "name"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("monthly_cents"))),
                    String.valueOf(c.getInt(c.getColumnIndexOrThrow("members"))),
                    String.valueOf(c.getInt(c.getColumnIndexOrThrow("my_turn"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("start_at"))),
                    str(c, "note"),
                    String.valueOf(roscaPaid(id)),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("payout_cents"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("payout_at"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("payout_received_at"))),
                    str(c, "payout_method"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("payout_account_id")))});
        }
        c.close();
        return out;
    }

    /** When his turn comes and what he will collect: the two numbers the app asks him for. */
    void setRoscaPayout(long id, long cents, long at) {
        ContentValues cv = new ContentValues();
        cv.put("payout_cents", cents);
        cv.put("payout_at", at);
        getWritableDatabase().update("rosca", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    /** Due from the day he named, until he says the money arrived. */
    public List<String[]> roscaDue(long now) {
        List<String[]> out = new ArrayList<String[]>();
        for (String[] row : roscaList()) {
            long at = Long.parseLong(row[9]);
            long received = Long.parseLong(row[10]);
            if (at > 0 && received == 0 && at <= now) {
                out.add(row);
            }
        }
        return out;
    }

    /** The soonest turn still to come, or 0 when nothing is set. Used to arm the one alarm. */
    long nextRoscaPayoutAt() {
        long best = 0L;
        for (String[] row : roscaList()) {
            long at = Long.parseLong(row[9]);
            if (at > 0 && Long.parseLong(row[10]) == 0 && (best == 0 || at < best)) {
                best = at;
            }
        }
        return best;
    }

    public int roscaPaid(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM rosca_payments WHERE rosca_id=?",
                new String[]{String.valueOf(id)});
        int n = 0;
        if (c.moveToFirst()) {
            n = c.getInt(0);
        }
        c.close();
        return n;
    }

    public void addRoscaPayment(long id, long amountCents, long at) {
        addRoscaPayment(id, amountCents, at, "كاش", 0L);
    }

    /**
     * One month paid into the circle. It is real money leaving him, so it is recorded as an expense
     * in «أقساط» exactly like an installment, not kept in a book of its own.
     */
    long addRoscaPayment(long id, long amountCents, long at, String method, long accountId) {
        ContentValues cv = new ContentValues();
        cv.put("rosca_id", id);
        cv.put("amount_cents", amountCents);
        cv.put("paid_at", at);
        long paymentId = getWritableDatabase().insert("rosca_payments", null, cv);
        long existingDebit = bankRowForRosca(amountCents, "out", accountId, at);
        if (existingDebit > 0) {
            // The debit is already in the ledger from its bank message: file it under «أقساط» and
            // stop, rather than adding a second expense for the same month.
            setExpenseCategory(existingDebit, "أقساط");
            return paymentId;
        }
        String name = "";
        for (String[] row : roscaList()) {
            if (Long.parseLong(row[0]) == id) {
                name = row[1];
                break;
            }
        }
        Expense e = new Expense();
        e.amountCents = amountCents;
        e.category = "أقساط";
        e.method = method == null || method.length() == 0 ? "كاش" : method;
        e.note = "جمعية " + name;
        e.createdAt = at;
        e.source = "rosca";
        e.kind = "rosca_payment";
        e.direction = "out";
        e.accountId = accountId;
        insertExpense(e);
        return paymentId;
    }

    /**
     * His turn came and the money arrived. It is ordinary income in «جمعية», the way he asked for
     * it, with the method he names: cash in hand or into one of his accounts.
     */
    void markRoscaReceived(long id, long at, String method, long accountId) {
        long cents = 0L;
        String name = "";
        for (String[] row : roscaList()) {
            if (Long.parseLong(row[0]) == id) {
                cents = Long.parseLong(row[8]);
                name = row[1];
                break;
            }
        }
        if (cents <= 0) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("payout_received_at", at);
        cv.put("payout_method", method == null ? "" : method);
        cv.put("payout_account_id", accountId);
        getWritableDatabase().update("rosca", cv, "_id=?", new String[]{String.valueOf(id)});
        long bank = bankRowForRosca(cents, "in", accountId, at);
        if (bank > 0) {
            // The bank already booked this money; filing it under «جمعية» makes it one entry.
            setExpenseCategory(bank, "جمعية");
            setRoscaPayoutExpense(id, bank);
            return;
        }
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = "جمعية";
        e.method = method == null || method.length() == 0 ? "كاش" : method;
        e.note = "قبض دور جمعية " + name;
        e.createdAt = at;
        e.source = "rosca";
        e.kind = "rosca_payout";
        e.direction = "in";
        e.accountId = accountId;
        insertExpense(e);
    }

    /**
     * The same money may already be in the ledger from a bank message. A جمعية pot that arrives as a
     * bank transfer is exactly that case, so it is matched rather than counted twice: the app-side
     * row is linked to the bank row and stops counting, and the bank row becomes the «جمعية» entry.
     */
    void linkAsSameMoney(long appRowId, long bankRowId) {
        if (appRowId <= 0 || bankRowId <= 0 || appRowId == bankRowId) {
            return;
        }
        ContentValues cv = new ContentValues();
        cv.put("internal", 1);
        cv.put("pair_id", bankRowId);
        getWritableDatabase().update("expenses", cv, "_id=?",
                new String[]{String.valueOf(appRowId)});
        ContentValues back = new ContentValues();
        back.put("pair_id", appRowId);
        getWritableDatabase().update("expenses", back, "_id=?",
                new String[]{String.valueOf(bankRowId)});
    }

    /**
     * A row the app recorded itself that is the same money as an incoming bank message, or 0. The
     * amount must match to the piastre and the two must sit within four days of each other; an
     * account is only compared when both sides name one.
     */
    long roscaRowForBank(long cents, String direction, long accountId, long when) {
        if (cents <= 0 || when <= 0) {
            return 0L;
        }
        long window = 4L * 24L * 3600L * 1000L;
        String kind = "in".equals(direction) ? "rosca_payout" : "rosca_payment";
        try (Cursor c = getReadableDatabase().query("expenses",
                new String[]{"_id", "created_at", "ledger_account_id"},
                "kind=? AND amount_cents=? AND IFNULL(internal,0)=0",
                new String[]{kind, String.valueOf(cents)}, null, null, "created_at DESC")) {
            while (c.moveToNext()) {
                long at = c.getLong(1);
                long acc = c.getLong(2);
                if (Math.abs(at - when) > window) {
                    continue;
                }
                if (accountId > 0 && acc > 0 && acc != accountId) {
                    continue;
                }
                return c.getLong(0);
            }
        }
        return 0L;
    }

    /** A bank row already in the ledger that this جمعية money is, or 0. */
    long bankRowForRosca(long cents, String direction, long accountId, long when) {
        if (cents <= 0 || when <= 0) {
            return 0L;
        }
        long window = 4L * 24L * 3600L * 1000L;
        try (Cursor c = getReadableDatabase().query("expenses",
                new String[]{"_id", "created_at", "ledger_account_id"},
                "amount_cents=? AND direction=? AND IFNULL(internal,0)=0 "
                        + "AND IFNULL(kind,'') NOT IN ('rosca_payout','rosca_payment') "
                        + "AND IFNULL(source,'')<>'rosca'",
                new String[]{String.valueOf(cents), direction}, null, null, "created_at DESC")) {
            while (c.moveToNext()) {
                long at = c.getLong(1);
                long acc = c.getLong(2);
                if (Math.abs(at - when) > window) {
                    continue;
                }
                if (accountId > 0 && acc > 0 && acc != accountId) {
                    continue;
                }
                return c.getLong(0);
            }
        }
        return 0L;
    }

    /** Points a جمعية row at the expense that actually holds its money. */
    void setRoscaPayoutExpense(long id, long expenseId) {
        ContentValues cv = new ContentValues();
        cv.put("payout_expense_id", expenseId);
        getWritableDatabase().update("rosca", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    /** A bank row that is the جمعية pot is filed under «جمعية», whatever the message said. */
    void setExpenseCategory(long expenseId, String category) {
        ContentValues cv = new ContentValues();
        cv.put("category", category);
        getWritableDatabase().update("expenses", cv, "_id=?",
                new String[]{String.valueOf(expenseId)});
    }

    /** The payments recorded on one جمعية, newest first: id, amount, paid_at. */
    public List<String[]> roscaPayments(long id) {
        List<String[]> out = new ArrayList<String[]>();
        try (Cursor c = getReadableDatabase().query("rosca_payments",
                new String[]{"_id", "amount_cents", "paid_at"},
                "rosca_id=?", new String[]{String.valueOf(id)}, null, null, "paid_at DESC")) {
            while (c.moveToNext()) {
                out.add(new String[]{String.valueOf(c.getLong(0)),
                        String.valueOf(c.getLong(1)), String.valueOf(c.getLong(2))});
            }
        }
        return out;
    }

    /** Undoes one payment, for the month he tapped by mistake. */
    void deleteRoscaPayment(long paymentId) {
        getWritableDatabase().delete("rosca_payments", "_id=?",
                new String[]{String.valueOf(paymentId)});
    }

    public void deleteRosca(long id) {
        getWritableDatabase().delete("rosca_payments", "rosca_id=?", new String[]{String.valueOf(id)});
        getWritableDatabase().delete("rosca", "_id=?", new String[]{String.valueOf(id)});
    }

    public long insertLoan(String person, String direction, long amountCents, String note,
                           long createdAt, long dueAt) {
        ContentValues cv = new ContentValues();
        cv.put("person", person);
        cv.put("direction", direction);
        cv.put("amount_cents", amountCents);
        cv.put("note", note);
        cv.put("created_at", createdAt);
        cv.put("due_at", dueAt);
        return getWritableDatabase().insert("loans", null, cv);
    }

    /** id, person, direction, amount, note, created_at, due_at, settled_at, paid */
    public List<String[]> loans() {
        List<String[]> out = new ArrayList<String[]>();
        Cursor c = getReadableDatabase().query("loans", null, null, null, null, null,
                "settled_at ASC, created_at DESC");
        while (c.moveToNext()) {
            out.add(new String[]{String.valueOf(c.getLong(c.getColumnIndexOrThrow("_id"))),
                    str(c, "person"), str(c, "direction"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("amount_cents"))),
                    str(c, "note"),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("created_at"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("due_at"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("settled_at"))),
                    String.valueOf(c.getLong(c.getColumnIndexOrThrow("paid_cents")))});
        }
        c.close();
        return out;
    }

    /**
     * Part of a loan coming back. Nothing is posted as income or spending: the money he lent is his
     * own returning, so the book records what came back and the loan closes when it is all there.
     */
    void payLoan(long id, long cents, long at) {
        if (cents <= 0) {
            return;
        }
        Cursor c = getReadableDatabase().query("loans",
                new String[]{"amount_cents", "paid_cents", "settled_at"},
                "_id=?", new String[]{String.valueOf(id)}, null, null, null);
        if (!c.moveToNext()) {
            c.close();
            return;
        }
        long amount = c.getLong(0);
        long paid = c.getLong(1) + cents;
        c.close();
        if (paid > amount) {
            paid = amount;
        }
        ContentValues cv = new ContentValues();
        cv.put("paid_cents", paid);
        if (paid >= amount) {
            cv.put("settled_at", at);
        }
        getWritableDatabase().update("loans", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void settleLoan(long id, long at) {
        ContentValues cv = new ContentValues();
        cv.put("settled_at", at);
        Cursor c = getReadableDatabase().query("loans", new String[]{"amount_cents"},
                "_id=?", new String[]{String.valueOf(id)}, null, null, null);
        if (c.moveToNext()) {
            cv.put("paid_cents", c.getLong(0));
        }
        c.close();
        getWritableDatabase().update("loans", cv, "_id=?", new String[]{String.valueOf(id)});
    }

    public void deleteLoan(long id) {
        getWritableDatabase().delete("loans", "_id=?", new String[]{String.valueOf(id)});
    }

    /** What he has actually recorded as paid on his أقساط, from the charge rows. */
    public long installmentPaidCents() {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(e.amount_cents),0) FROM installment_charges ch "
                        + "LEFT JOIN expenses e ON e._id=ch.expense_id", null);
        long v = 0;
        if (c.moveToFirst()) {
            v = c.getLong(0);
        }
        c.close();
        return v;
    }

    public int installmentChargeCount() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM installment_charges", null);
        int n = 0;
        if (c.moveToFirst()) {
            n = c.getInt(0);
        }
        c.close();
        return n;
    }

}
