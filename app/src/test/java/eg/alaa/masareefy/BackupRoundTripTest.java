package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Proves the backup file carries every row back onto a fresh install: same ids, same values,
 * and nothing duplicated when the same file is restored twice.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class BackupRoundTripTest {

    private static final String DB = "masareefy.db";

    private static ExpenseDb seeded(Context ctx) {
        ExpenseDb db = new ExpenseDb(ctx);
        SQLiteDatabase d = db.getWritableDatabase();

        ContentValues e = new ContentValues();
        e.put("amount_cents", 125050);
        e.put("category", "اكل");
        e.put("method", "كاش");
        e.put("created_at", 1765000000000L);
        d.insert("expenses", null, e);

        ContentValues a = new ContentValues();
        a.put("name", "CIB");
        a.put("balance_cents", 843210);
        a.put("created_at", 1765000000000L);
        d.insert("accounts", null, a);

        ContentValues l = new ContentValues();
        l.put("person", "Ahmed");
        l.put("direction", "out");
        l.put("amount_cents", 30000);
        l.put("created_at", 1765000000000L);
        d.insert("loans", null, l);

        ContentValues s = new ContentValues();
        s.put("k", "inst_remaining_manual");
        s.put("v", "11000");
        d.insert("app_settings", null, s);
        return db;
    }

    @Test
    public void everyRowComesBackOntoAFreshInstall() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.deleteDatabase(DB);

        ExpenseDb first = seeded(ctx);
        long expenseId = idOf(first.getWritableDatabase(), "expenses", "amount_cents", 125050);
        long accountId = idOf(first.getWritableDatabase(), "accounts", "name", "CIB");
        long loanId = idOf(first.getWritableDatabase(), "loans", "person", "Ahmed");

        String json = Backup.dump(first);
        String before = Backup.verify(first, json);
        assertTrue("the file matches the database it came from: " + before,
                before.startsWith("MATCH "));
        int rows = Integer.parseInt(before.substring("MATCH ".length()).trim());
        assertTrue("the file holds real data: " + rows, rows >= 4);
        first.close();

        // a fresh install: the old database is gone and the app builds a new one
        ctx.deleteDatabase(DB);
        ExpenseDb second = new ExpenseDb(ctx);
        int restored = Backup.restore(second, json);
        assertEquals("every row was written back", rows, restored);
        assertEquals("the fresh install now matches the file exactly",
                before, Backup.verify(second, json));

        SQLiteDatabase d = second.getWritableDatabase();
        assertEquals("the expense kept its id", expenseId,
                idOf(d, "expenses", "amount_cents", 125050));
        assertEquals("the account kept its id", accountId,
                idOf(d, "accounts", "name", "CIB"));
        assertEquals("the loan kept its id", loanId, idOf(d, "loans", "person", "Ahmed"));
        assertEquals("the setting came back", "11000", text(d, "app_settings", "v", "k",
                "inst_remaining_manual"));
        assertEquals("no duplicate expense", 1, count(d, "expenses"));
        second.close();
    }

    @Test
    public void restoringTheSameFileTwiceChangesNothing() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.deleteDatabase(DB);

        ExpenseDb first = seeded(ctx);
        String json = Backup.dump(first);
        String once = Backup.verify(first, json);
        first.close();

        ctx.deleteDatabase(DB);
        ExpenseDb second = new ExpenseDb(ctx);
        Backup.restore(second, json);
        String afterFirst = Backup.verify(second, json);
        Backup.restore(second, json);
        String afterSecond = Backup.verify(second, json);
        assertEquals("a second restore does not duplicate anything", afterFirst, afterSecond);
        assertEquals(once, afterSecond);
        second.close();
    }

    private static long idOf(SQLiteDatabase d, String table, String column, Object value) {
        Cursor c = d.rawQuery("SELECT _id FROM " + table + " WHERE " + column + " = ?",
                new String[]{String.valueOf(value)});
        try {
            return c.moveToFirst() ? c.getLong(0) : -1;
        } finally {
            c.close();
        }
    }

    private static String text(SQLiteDatabase d, String table, String column,
                              String whereColumn, String whereValue) {
        Cursor c = d.rawQuery("SELECT " + column + " FROM " + table + " WHERE " + whereColumn
                + " = ?", new String[]{whereValue});
        try {
            return c.moveToFirst() ? c.getString(0) : null;
        } finally {
            c.close();
        }
    }

    private static int count(SQLiteDatabase d, String table) {
        Cursor c = d.rawQuery("SELECT count(*) FROM " + table, null);
        try {
            return c.moveToFirst() ? c.getInt(0) : -1;
        } finally {
            c.close();
        }
    }
}
