package eg.alaa.masareefy;

import android.app.Activity;
import android.app.Application;
import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class VodafoneCashSmsTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private final Activity owner = Robolectric.buildActivity(Activity.class).setup().get();
    private static final String IN = "تم استلام مبلغ 37.40 جنيه من رقم 01000000728 المسجل بإسم اسم توضيحي على رقم محفظتك  01000000463.\n"
            + "رقم العملية: 77119007182288\nرصيدك الحالي: 137.40 جنيه\nتاريخ العملية: 07:19 26-11-07\n"
            + "تابع كل مصروفاتك من تاريخ المعاملات على أبلكيشن أنا فودافون https://example.invalid";
    private static String out(String fee, String balance) {
        return "تم تحويل 19.25 جنيه لرقم 01100000613 مصاريف الخدمة " + fee
                + " جنيه رصيد حسابك فى فودافون كاش الحالي " + balance
                + ".\nتاريخ العملية 18:31 26-11-09 :\nرقم العملية 331118220020 :";
    }
    private Account wallet(ExpenseDb db, String provider, String mask, long balance) {
        Account a = new Account(); a.name = "محفظة تجريبية"; a.provider = provider; a.mask = mask; a.balanceCents = balance;
        db.saveAccount(a); return a;
    }
    private int ingest(ExpenseDb db, String body, long offset) {
        return SmsIngest.storeStatus(app, db, null, "DemoWallet", body, 1800000000000L + offset, true);
    }

    @Test public void incomingDateIsYearFirstAndNatureIsRequired() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = wallet(db, "vodafonecash", "00201000000463", 10000);
            assertEquals(SmsIngest.STORED, ingest(db, IN, 0));
            assertEquals(SmsIngest.DUPLICATE, ingest(db, IN.replace("تابع", "شوف"), 10000));
            PendingExpense p = db.pendingList().get(0);
            Calendar at = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
            at.setTimeInMillis(p.happenedAt);
            assertEquals(2026, at.get(Calendar.YEAR));
            assertEquals(Calendar.NOVEMBER, at.get(Calendar.MONTH));
            assertEquals(7, at.get(Calendar.DAY_OF_MONTH));
            assertEquals(19, at.get(Calendar.MINUTE));
            assertEquals("01000000728", p.counterpartyPhone);
            assertEquals("اسم توضيحي", p.payee);
            assertEquals("77119007182288", p.reference);
            assertEquals(a.id, db.smsAccount(p).id);
            assertNull(PendingCard.record(owner, db, p));
            assertNotNull(PendingCard.record(owner, db, p, CreditNature.PERSON));
            assertEquals(13740, db.account(a.id).balanceCents);
            assertEquals(0, db.balanceChecks(false).get(0).gapCents);
        }
    }

    @Test public void externalDebitCostsPrincipalAndSeparatePiastreFee() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = wallet(db, "vodafonecash", "01000000463", 10000);
            assertEquals(SmsIngest.STORED, ingest(db, out("0.07", "80.68"), 0));
            PendingExpense p = db.pendingList().get(0);
            assertEquals(7, p.feeCents);
            assertEquals("01100000613", p.counterpartyPhone);
            assertEquals("", p.merchant);
            assertNotNull(PendingCard.record(owner, db, p));
            assertEquals(1932, db.sumSince(0, "out"));
            assertEquals(2, db.allExpenses().size());
            assertEquals(8068, db.account(a.id).balanceCents);
            assertEquals(0, db.balanceChecks(false).get(0).gapCents);
        }
    }

    @Test public void ownedWalletTransferNeverCountsPrincipalAndZeroFeeCreatesNoExpense() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account from = wallet(db, "vodafonecash", "01000000463", 10000);
            Account to = wallet(db, "etisalatcash", "01100000613", 1000);
            assertEquals(SmsIngest.STORED, ingest(db, out("0.00", "80.75"), 0));
            assertNotNull(PendingCard.record(owner, db, db.pendingList().get(0)));
            assertEquals(8075, db.account(from.id).balanceCents);
            assertEquals(2925, db.account(to.id).balanceCents);
            assertEquals(0, db.sumSince(0, "out"));
            assertEquals(0, db.sumSince(0, "in"));
            assertEquals(2, db.allExpenses().size());
            assertEquals(0, db.balanceChecks(false).get(0).gapCents);
        }
    }

    @Test public void topupUsesTheDebitedAmountAsOneExpenseAndArrivalTime() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = wallet(db, "vodafonecash", "01000000463", 10000);
            String body = "تم شحن رصيد ب 16.50 ج بنجاح إلى رقم 01100000613 وخصم 21.25 ج من محفظتك شاملة الضريبة; "
                    + "رصيد حسابك في فودافون كاش الحالي 78.75.";
            assertEquals(SmsIngest.STORED, ingest(db, body, 0));
            assertEquals(SmsIngest.DUPLICATE, ingest(db, body, 15000));
            PendingExpense p = db.pendingList().get(0);
            assertEquals("vodafone_wallet_topup", p.kind);
            assertEquals(2125, p.amountCents);
            assertEquals(0, p.feeCents);
            assertEquals("", p.reference);
            assertEquals(0, p.happenedAt);
            assertEquals(1800000000000L, PendingCard.record(owner, db, p).createdAt);
            assertEquals(7875, db.account(a.id).balanceCents);
            assertEquals(2125, db.sumSince(0, "out"));
            assertEquals(1, db.allExpenses().size());
        }
    }

    @Test public void balanceOnlyCreatesReconciliationWithoutChangingLedgerOrBalance() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = wallet(db, "vodafonecash", "01000000463", 10000);
            assertEquals(SmsIngest.STORED, ingest(db,
                    "رصيد حسابك فى فودافون كاش الحالي88.75 جنيه؛ تاريخ العملية 15:31 26-11-12 رقم العملية447701107780.", 0));
            PendingExpense p = db.pendingList().get(0);
            assertTrue(p.isWalletBalance());
            assertEquals(0, p.amountCents);
            assertEquals(8875, p.balanceCents);
            assertNull(PendingCard.record(owner, db, p));
            assertTrue(db.confirmWalletBalance(p));
            assertFalse(db.confirmWalletBalance(p));
            assertEquals(10000, db.account(a.id).balanceCents);
            assertEquals(1125, db.balanceChecks(true).get(0).gapCents);
            assertTrue(db.allExpenses().isEmpty());
        }
    }

    @Test public void sameNumberCreditPostsOnlyTheKnownWalletLegAndSkipsNature() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = wallet(db, "vodafonecash", "01000000463", 10000);
            Account unrelated = wallet(db, "etisalatcash", "01100000613", 2500);
            assertEquals(SmsIngest.STORED, ingest(db, IN.replace("01000000728", "+201000000463"), 0));
            PendingExpense p = db.pendingList().get(0);
            assertTrue(p.isOwnWalletCredit());
            assertFalse(p.requiresCreditNature());
            assertEquals(R.color.ink_text, MoneyColor.role(p));
            Expense e = PendingCard.record(owner, db, p);
            assertNotNull(e);
            assertTrue(e.isMovement());
            assertEquals(0, db.sumSince(0, "in"));
            assertEquals(0, db.sumSince(0, "out"));
            assertEquals(13740, db.account(a.id).balanceCents);
            assertEquals(2500, db.account(unrelated.id).balanceCents);
            assertEquals(1, db.allExpenses().size());
        }
    }

    @Test public void sameNumberPrefillCanBeChangedBeforePosting() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            wallet(db, "vodafonecash", "01000000463", 10000);
            assertEquals(SmsIngest.STORED, ingest(db, IN.replace("01000000728", "+201000000463"), 0));
            assertTrue(db.allExpenses().isEmpty());
            Expense posted = PendingCard.record(owner, db, db.pendingList().get(0), CreditNature.REFUND);
            assertNotNull(posted);
            assertFalse(posted.isMovement());
            assertEquals("refund", posted.kind);
            assertEquals(0, db.sumSince(0, "in"));
        }
    }
}
