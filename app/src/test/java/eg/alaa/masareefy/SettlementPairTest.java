package eg.alaa.masareefy;

import android.app.Application;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class SettlementPairTest {
    private final Application app = RuntimeEnvironment.getApplication();

    private Account account(ExpenseDb db, String kind, String mask, long balance) {
        Account a = new Account();
        a.name = "حساب تجريبي"; a.kind = kind; a.mask = mask; a.provider = "cib"; a.balanceCents = balance;
        db.saveAccount(a);
        return a;
    }
    private void queue(ExpenseDb db, String body) {
        assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, null, "CIB", body, 1800000000000L, true));
    }
    private static String debit(String mask, String amount) {
        return "Your account ending with ********" + mask + " is debited with amount EGP " + amount
                + "DR On 17 NOV 2026 with transfer to  another account. For more information, please contact 19666.";
    }
    private static String credit(String mask, String amount) {
        return "تم سداد مبلغ " + amount + " جم فى بطاقتكم الائتمانية المنتهية بـ " + mask + " بتاريخ 17-11-26";
    }

    @Test public void uniqueOwnedPairPostsOneTransferAndCannotRepeat() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account bank = account(db, "debit", "********8801", 1000000);
            Account card = account(db, "credit", "9902", -200000);
            queue(db, debit("8801", "249.53"));
            queue(db, credit("9902", "249.53"));
            List<SettlementPair> pairs = SettlementPair.find(db, db.pendingList());
            assertEquals(1, pairs.size());
            assertFalse(pairs.get(0).debit.hasTime);
            assertEquals(pairs.get(0).debit.happenedAt, pairs.get(0).credit.happenedAt);
            assertTrue(db.confirmSettlement(pairs.get(0)));
            assertFalse(db.confirmSettlement(pairs.get(0)));
            assertEquals(975047, db.account(bank.id).balanceCents);
            assertEquals(-175047, db.account(card.id).balanceCents);
            assertEquals(2, db.allExpenses().size());
            assertTrue(db.allExpenses().get(0).internal);
            assertTrue(db.allExpenses().get(1).internal);
            assertEquals(0, db.sumSince(0, "out"));
            assertEquals(0, db.sumSince(0, "in"));
            assertTrue(db.pendingList().isEmpty());
        }
    }

    @Test public void unownedAmbiguousAndSeparatedPairsDoNotPost() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            account(db, "debit", "********8801", 1000000);
            queue(db, debit("8801", "441.68"));
            queue(db, credit("9902", "441.68"));
            assertTrue(SettlementPair.find(db, db.pendingList()).isEmpty());
            account(db, "credit", "9902", -200000);
            SettlementPair pair = SettlementPair.find(db, db.pendingList()).get(0);
            pair.separate(db);
            assertFalse(db.confirmSettlement(pair));
            assertTrue(SettlementPair.find(db, db.pendingList()).isEmpty());
            assertEquals(2, db.pendingList().size());
            assertTrue(db.allExpenses().isEmpty());
        }
    }

    @Test public void refundIsPositiveSeparateAndNetsSpendWithoutIncomeOrPayment() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account card = account(db, "credit", "9913", -8235);
            Expense purchase = new Expense();
            purchase.amountCents = 8235;
            purchase.kind = "card";
            purchase.accountId = card.id;
            purchase.accountMask = card.mask;
            purchase.createdAt = 1799999999000L;
            db.insertExpense(purchase);
            queue(db, "لقد تم رد EGP82.35 على بطاقتكم الائتمانية المنتهية بـ# 9913 من متجر تجريبي . "
                    + "يرجى ملاحظة أن هذا المبلغ سيتم إضافته إلى رصيد بطاقتك ولا يتم اعتباره بمثابة دفعة للمديونيات المستحقة لهذا الشهر.");
            PendingExpense p = db.pendingList().get(0);
            assertEquals("refund", p.kind);
            assertEquals("متجر تجريبي", p.merchant);
            assertEquals("9913", p.cardLast4);
            assertEquals(8235, p.amountCents);
            assertEquals(0, p.happenedAt);
            assertEquals(0, p.availableLimitCents);
            assertFalse(p.requiresPostingRule());
            android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
            Expense refund = PendingCard.record(owner, db, p);
            assertNotNull(refund);
            assertEquals("مرتجع", refund.category);
            assertEquals(R.color.money_income, MoneyColor.role(refund));
            assertEquals(1800000000000L, refund.createdAt);
            assertEquals(8235, refund.amountCents);
            assertEquals(0, db.account(card.id).balanceCents);
            assertEquals(2, db.allExpenses().size());
            assertEquals(0, db.sumSince(0, "in"));
            assertEquals(0, db.sumSince(0, "out"));
            assertEquals(8235, db.cardOutstanding(card.mask));
        }
    }
}
