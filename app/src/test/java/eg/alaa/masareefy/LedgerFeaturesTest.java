package eg.alaa.masareefy;

import static org.junit.Assert.*;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class LedgerFeaturesTest {
    @Test public void splitHasOneMovementAndConservesExpenseTotals() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            long time = ReportDemo.day(11, 2).getTimeInMillis();
            Expense e = row(time, 30_000, "أكل", "out", "");
            Map<String, Long> parts = new LinkedHashMap<>();
            parts.put("أكل", 20_000L);
            parts.put("عمل", 10_000L);
            long id = db.insertSplitExpense(e, parts);
            db.insertExpense(row(time, 90_000, "أكل", "out", "transfer"));
            db.insertExpense(row(time, 90_000, "أكل", "in", "transfer"));
            db.insertExpense(row(time, 60_000, "عمل", "out", "card_payment"));
            assertEquals(4, db.allExpenses().size());
            assertEquals(parts, db.allExpenses().get(0).parts);
            assertEquals(30_000, db.sumBetween(time, time, "out"));
            assertEquals(0, db.sumBetween(time, time, "in"));
            assertEquals(30_000, db.sumSince(time));
            assertEquals(30_000, db.dayStats(time, time)[1]);
            assertEquals(1, db.countSince(time));
            assertEquals(30_000, db.budgetSpentSince(time));
            assertEquals(20_000, db.spentCategory("أكل", time));
            assertEquals(10_000, db.spentCategory("عمل", time));
            assertEquals("20000", db.topCategoriesBetween(time, time, 3).get(0)[1]);
            assertArrayEquals(new long[]{10_000, 20_000}, db.essentialSplit(time));
            db.deleteExpense(id);
            assertEquals(0, db.spentCategory("أكل", time));
        }
    }

    @Test public void duplicateWindowPersistsAfterReviewAndIncludesFiveMinuteBoundary() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            long t = 1_800_000_000_000L;
            long id = db.captureSms(pending("1", t), "identity", "text1");
            assertTrue(id > 0);
            db.deletePending(id);
            assertEquals(-1, db.captureSms(pending("2", t + 300_000), "identity", "text2"));
            assertTrue(db.captureSms(pending("3", t + 300_001), "identity", "text3") > 0);
            assertTrue(db.captureSms(pending("4", t + 15), "different-reference", "text4") > 0);
            assertEquals(-1, db.captureSms(pending("1", t), "identity", "text1"));
            assertEquals(2, db.pendingList().size());
        }
    }

    @Test public void statementOnlyMatchesExactAccountDirectionDateAndAmount() throws Exception {
        String sample = "Date,Description,Debit,Credit\r\n"
                + "2026-11-02,\"Coffee, corner\",30,\r\n"
                + "2026-11-02,Refund,,50\r\n"
                + "2026-11-02,Ticket,10,\r\n"
                + "2026-11-02,Ticket,10,\r\n";
        List<StatementCsv.Line> csv = StatementCsv.read(new StringReader(sample), true);
        assertEquals("Coffee, corner", csv.get(0).description);
        long date = ReportDemo.day(11, 2).getTimeInMillis();
        Expense coffee = row(date, 3000, "أكل", "out", ""); coffee.accountMask = "9990";
        Expense matchWrongAccount = row(date, 5000, "أكل", "in", ""); matchWrongAccount.accountMask = "1110";
        Expense ticket = row(date, 1000, "أكل", "out", ""); ticket.accountMask = "9990";
        Expense unlisted = row(date, 7000, "أكل", "in", ""); unlisted.accountMask = "9990";
        StatementCsv.Comparison x = StatementCsv.compare(csv, java.util.Arrays.asList(coffee,
                matchWrongAccount, ticket, unlisted), "9990", TimeZone.getTimeZone("Africa/Cairo"));
        assertEquals(1, x.matched);
        assertEquals(1, x.notInApp.size());
        assertEquals(2, x.ambiguous.size());
        assertEquals(1, x.notInStatement.size());
    }

    private static PendingExpense pending(String hash, long when) {
        PendingExpense p = new PendingExpense(); p.sourceHash = hash; p.receivedAt = when;
        p.amountCents = 100; return p;
    }
    private static Expense row(long at, long cents, String category, String direction, String kind) {
        Expense e = new Expense(); e.createdAt = at; e.amountCents = cents; e.category = category;
        e.direction = direction; e.kind = kind; return e;
    }
}
