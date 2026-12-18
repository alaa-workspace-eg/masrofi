package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** The Arab Bank pattern against both directions, built from the fields he described. */
@RunWith(RobolectricTestRunner.class)
public class SmsPatternTest {

    private SmsParser parser() {
        Context ctx = RuntimeEnvironment.getApplication();
        return SmsParser.from(ctx);
    }

    @Test
    public void outgoingInstantTransfer() {
        String body = "EG\nتم تنفيذ تحويل لحظي بمبلغ EGP 1,412.75 بتاريخ 14/10/2026 11:05. "
                + "من حسابك 733*9025 الى سامي فؤاد رقم مرجعي123456789 "
                + "الرصيد المتوفر EGP 9,610.85 للمزيد 19666";
        SmsParser.Result r = parser().parse("ArabBank", body);
        assertNotNull(r);
        assertEquals(141275L, r.amountCents);
        assertEquals("البنك العربي", r.patternLabel);
        assertEquals("out", r.direction);
        assertEquals("سامي فؤاد", r.payee);
        assertEquals("123456789", r.reference);
        assertEquals(961085L, r.balanceCents);
        assertEquals("تحويلات", r.category);
        assertEquals("instant_transfer_debit", r.kind);
    }

    @Test
    public void incomingInstantTransfer() {
        String body = "EG\nتم اضافة تحويل لحظي بمبلغ 620.00 في 14/10/2026 12:40 "
                + "الى حسابك 733*9025 من شركة النور رقم مرجعي 987654321 "
                + "الرصيد المتوفر EGP 9,830.45 للمزيد 19666";
        SmsParser.Result r = parser().parse("ArabBank", body);
        assertNotNull(r);
        assertEquals(62000L, r.amountCents);
        assertEquals("in", r.direction);
        assertEquals("شركة النور", r.payee);
        assertEquals("987654321", r.reference);
        assertEquals(983045L, r.balanceCents);
        assertEquals("دخل آخر", r.category);
    }

    /** Salary credit: date only, no balance, direction from the noun راتب. */
    @Test
    public void salaryCredit() {
        String body = "EG\nقيد راتب بمبلغ EGP 13,500.00 لحساب 733*9025 بتاريخ 09/09/2026 .";
        SmsParser.Result r = parser().parse("ArabBank", body);
        assertNotNull(r);
        assertEquals(1350000L, r.amountCents);
        assertEquals("in", r.direction);
        assertEquals("راتب", r.category);
        assertEquals("البنك العربي", r.patternLabel);
        assertEquals(0L, r.balanceCents);
        assertFalse(r.hasTime);
    }

    /** CIB credit card in English: wallet kept, available limit read, merchant normalised. */
    @Test
    public void cibCardCharge() {
        String body = "Your credit card ending with#5071 using CIB Pay was charged for EGP 2,045.75 "
                + "at XZQWV testshop on 05/11/26  at 18:20. Card available limit is EGP 24,388.40. "
                + "For more details, please visit https://cibegypt.com/e";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(204575L, r.amountCents);
        assertEquals("5071", r.cardLast4);
        assertEquals("CIB Pay", r.wallet);
        assertEquals(2438840L, r.availableLimitCents);
        assertEquals("testshop", r.merchant);
        assertEquals("out", r.direction);
        assertEquals("card", r.kind);
        assertEquals(0L, r.balanceCents);
        assertTrue(r.hasTime);
    }

    @Test
    public void creditPurchaseAcceptsHashTailAndDomesticLimitOnly() {
        SmsParser.Result r = parser().parse("CIB", "Your credit card #8251 was charged for EGP 81.45 "
                + "at Sample Store on 10/12/26  at 18:43. Available limit is  3006.52 "
                + "and the available international limit to use is EGP 450.21");
        assertNotNull(r);
        assertEquals("cib-credit-card", r.patternId);
        assertEquals("8251", r.accountMask);
        assertEquals(8145, r.amountCents);
        assertEquals(300652, r.availableLimitCents);
        assertEquals(0, r.balanceCents);
        assertEquals("", r.wallet);
        assertEquals("Sample Store", r.merchant);
    }

    @Test
    public void englishCreditPurchasePostsLiabilityNotBalanceReconciliation() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account card = new Account();
            card.name = "كارت تجريبي";
            card.kind = "credit";
            card.mask = "7319";
            card.limitCents = 900000;
            card.balanceCents = -20000;
            db.saveAccount(card);
            String body = "Your credit card ending with#7319 using CIB Pay was charged for EGP 291.00 "
                    + "at Sample Grocer on 07/12/26  at 09:34. Card available limit is EGP  8509.00. "
                    + "For more details, please visit https://example.invalid/test";
            SmsParser.Result parsed = parser().parse("CIB", body);
            assertNotNull(parsed);
            assertEquals("Sample Grocer", parsed.merchant);
            assertEquals("7319", parsed.accountMask);
            assertEquals("", parsed.reference);
            java.util.Calendar time = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Africa/Cairo"));
            time.clear();
            time.set(2026, java.util.Calendar.DECEMBER, 7, 9, 34);
            assertEquals(time.getTimeInMillis(), parsed.happenedAt);
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, time.getTimeInMillis(), true));
            Expense expense = PendingCard.record(owner, db, db.pendingList().get(0));
            assertNotNull(expense);
            assertEquals(card.id, expense.accountId);
            assertEquals(29100, expense.amountCents);
            assertFalse(expense.isMovement());
            assertEquals(-49100, db.account(card.id).balanceCents);
            assertEquals(900000, db.account(card.id).limitCents);
            assertEquals(850900, db.cardAvailable(card.id, -1));
            ExpenseDb.CreditCheck check = db.creditCheck(db.account(card.id));
            assertNotNull(check);
            assertEquals(49100, check.outstanding);
            assertEquals(29100, check.recorded);
            assertEquals(20000, check.difference);
            db.recordCardAvailable(card.id, 123, time.getTimeInMillis() - 1);
            assertEquals(850900, db.cardAvailable(card.id, -1));
            assertTrue(db.balanceChecks(true).isEmpty());
        }
    }

    /** A biller code arrives categorised, with the display name instead of the raw code. */
    @Test
    public void billerCode() {
        String body = "Your credit card ending with#5071 was charged for EGP 412.00 at WE-FBB-Pre "
                + "on 05/11/26 at 18:45. Card available limit is EGP 23,905.25. "
                + "For more details, please visit https://cibegypt.com/e";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(41200L, r.amountCents);
        assertEquals("فواتير", r.category);
        assertEquals("موبايل وإنترنت", r.subcategory);
        assertEquals("WE — إنترنت أرضي", r.merchant);
        assertEquals("", r.wallet);
    }


    /** CIB Arabic instant transfer into the debit card: direction from the account phrase. */
    @Test
    public void cibArabicIncomingTransfer() {
        String body = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 3,412.00 جم "
                + "إلى حسابك المنتهي بـ ********6621 من SAMPLE USER NAME "
                + "برقم مرجعي 771204 بتاريخ 14-10-2026 11:05 "
                + "للمزيد، برجاء الاتصال بـ 19666";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(341200L, r.amountCents);
        assertEquals("in", r.direction);
        assertEquals("6621", r.cardLast4);
        assertEquals("debit", r.cardType);
        assertEquals("771204", r.reference);
        assertEquals("SAMPLE USER NAME", r.payee);
        assertEquals("دخل آخر", r.category);
        assertEquals("instant_transfer_credit", r.kind);
        assertEquals(0L, r.balanceCents);
        assertTrue(r.hasTime);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(r.happenedAt);
        assertEquals(14, c.get(java.util.Calendar.DAY_OF_MONTH));
        assertEquals(java.util.Calendar.OCTOBER, c.get(java.util.Calendar.MONTH));
        assertEquals(2026, c.get(java.util.Calendar.YEAR));
    }

    @Test
    public void cibInstantDebitWithoutCounterpartyKeepsTheReferenceAndPostsAsExpense() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        String body = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 184.22 جم من حسابك المنتهي بـ "
                + "********7351 برقم مرجعي DEMO-A2B98 بتاريخ 06-11-2026 16:25 للمزيد، برجاء الاتصال بـ 19666";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals("instant_transfer_debit", r.kind);
        assertEquals("out", r.direction);
        assertEquals("7351", r.cardLast4);
        assertEquals("DEMO-A2B98", r.reference);
        assertEquals("", r.payee);
        assertEquals(0, r.balanceCents);
        assertTrue(r.hasTime);
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, 1800000000000L, true));
            assertEquals(SmsIngest.DUPLICATE, SmsIngest.storeStatus(app, db, parser(), "CIB",
                    body.replace("اتصال", "اتصال "), 1800000010000L, true));
            PendingExpense p = db.pendingList().get(0);
            assertFalse(p.requiresCreditNature());
            Expense recorded = PendingCard.record(owner, db, p);
            assertNotNull(recorded);
            assertEquals("", recorded.note);
            assertEquals("إنستاباي", recorded.method);
            assertTrue(db.nameInstantRecipient(recorded.id, "مستلم تجريبي"));
            assertFalse(db.nameInstantRecipient(recorded.id, "اسم تاني"));
            assertEquals("مستلم تجريبي", db.allExpenses().get(0).note);
            assertEquals(18422, db.sumSince(0, "out"));
            assertEquals(0, db.sumSince(0, "in"));
        }
    }

    @Test
    public void cibIncomingInstantTransferCarriesSenderButCannotPostWithoutNature() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        String body = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 79.45 جم إلى حسابك المنتهي بـ "
                + "********3251 من SAMPLE J DOE برقم مرجعي DEMO-I81 بتاريخ 07-11-2026 09:23 للمزيد، برجاء الاتصال بـ 19666";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals("instant_transfer_credit", r.kind);
        assertEquals("in", r.direction);
        assertEquals("SAMPLE J DOE", r.payee);
        assertEquals("DEMO-I81", r.reference);
        assertEquals("3251", r.cardLast4);
        assertTrue(r.hasTime);
        assertEquals(0, r.balanceCents);
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, 1800000000000L, true));
            PendingExpense p = db.pendingList().get(0);
            assertTrue(p.requiresCreditNature());
            assertNull(PendingCard.record(owner, db, p));
            assertEquals(0, db.sumSince(0, "in"));
            Expense posted = PendingCard.record(owner, db, p, CreditNature.PERSON);
            assertNotNull(posted);
            assertEquals("SAMPLE J DOE", posted.note);
            assertEquals(7945, db.sumSince(0, "in"));
        }
    }

    @Test
    public void cibDebitPurchaseReconcilesADebitAccountToThePiastre() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        String body = "يرجى العلم انه تم تنفيذ عملية شراء لحظي من حسابك المنتهي بـ ********4203 "
                + "بمبلغ 47.53 جم من شحن موبايل تجريبي برقم مرجعي DEMO-P1 بتاريخ 08-11-2026 11:29 "
                + "الرصيد المتاح 0.00 جم للمزيد، برجاء الاتصال بـ 19666.";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals("cib_debit_purchase", r.kind);
        assertEquals("شحن موبايل تجريبي", r.merchant);
        assertEquals("DEMO-P1", r.reference);
        assertEquals("إنستاباي", r.method);
        assertEquals("فواتير", r.category);
        assertEquals("موبايل وإنترنت", r.subcategory);
        assertEquals(0, r.balanceCents);
        assertEquals(0, r.availableLimitCents);
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = new Account(); a.name = "حساب تجريبي"; a.mask = "********4203";
            a.kind = "debit"; a.balanceCents = 4853; db.saveAccount(a);
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, 1800000000000L, true));
            PendingExpense p = db.pendingList().get(0);
            assertTrue(p.hasAccountBalance());
            assertNotNull(PendingCard.record(owner, db, p));
            assertEquals(100, db.account(a.id).balanceCents);
            assertEquals(100, db.balanceChecks(true).get(0).gapCents);
            assertEquals(-1, db.cardAvailable(a.id, -1));
        }
    }

    @Test
    public void cibAtmMovesBothAccountsAndReconcilesOnce() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account bank = new Account(); bank.name = "حساب تجريبي"; bank.mask = "********3209";
            bank.debitCardTail = "9810"; bank.provider = "cib"; bank.balanceCents = 50000; db.saveAccount(bank);
            Account wrong = new Account(); wrong.name = "حساب تاني"; wrong.mask = "********9810";
            wrong.provider = "cib"; db.saveAccount(wrong);
            String body = "تم سحب مبلغ  EGP 135.55 من بطاقة الخصم المباشر المنتهية بـ **9810 "
                    + "من SAMPLE ATM 881 في 06/11/26 19:20 ، الرصيد المتاح EGP 364.45";
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, 1800000000000L, true));
            PendingExpense p = db.pendingList().get(0);
            assertTrue(p.isAtm());
            assertFalse(p.requiresPostingRule());
            assertTrue(p.hasAccountBalance());
            assertTrue(p.hasTime);
            assertEquals("SAMPLE ATM 881", p.payee);
            assertEquals(13555, p.amountCents);
            assertEquals(36445, p.balanceCents);
            assertEquals(bank.id, db.smsAccount(p).id);
            assertFalse(db.recordPending(p, new Expense()));
            assertEquals(50000, db.account(bank.id).balanceCents);
            assertTrue(db.balanceChecks(true).isEmpty());
            assertTrue(db.allExpenses().isEmpty());
            assertNull(db.confirmAtm(p));
            Account cash = new Account(); cash.name = "نقدي تجريبي"; cash.kind = "cash";
            cash.balanceCents = 500; db.saveAccount(cash);
            assertNotNull(db.confirmAtm(p));
            assertNull(db.confirmAtm(p));
            assertEquals(36445, db.account(bank.id).balanceCents);
            assertEquals(14055, db.account(cash.id).balanceCents);
            assertEquals(0, db.balanceChecks(false).get(0).gapCents);
            assertEquals(0, db.sumSince(0, "out"));
            assertEquals(0, db.sumSince(0, "in"));
        }
    }

    /** CIB English debit notice: DR amount, a month name and no time at all. */
    @Test
    public void cibEnglishDebitNotice() {
        String body = "Your account ending with ********6621 is debited with amount EGP 3,412.49DR "
                + "On 14 OCT 2026 with transfer to another account. "
                + "For more information, please contact 19666.";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(341249L, r.amountCents);
        assertEquals("out", r.direction);
        assertEquals("6621", r.cardLast4);
        assertEquals("debit", r.cardType);
        assertEquals("cib_settlement_debit", r.kind);
        assertFalse(r.hasTime);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(r.happenedAt);
        assertEquals(14, c.get(java.util.Calendar.DAY_OF_MONTH));
        assertEquals(java.util.Calendar.OCTOBER, c.get(java.util.Calendar.MONTH));
    }

    /** سداد: a payment to the credit card, its own kind, never spending. */
    @Test
    public void cibCardPayment() {
        String body = "تم سداد مبلغ 3,412.49 جم فى بطاقتكم الائتمانية المنتهية بـ 5071 بتاريخ 14-10-26";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(341249L, r.amountCents);
        assertEquals("cib_settlement_credit", r.kind);
        assertEquals("credit", r.cardType);
        assertEquals("5071", r.cardLast4);
        assertEquals("تحويلات", r.category);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(r.happenedAt);
        assertEquals(2026, c.get(java.util.Calendar.YEAR));
    }

    /** جم, EGP, ج.م and no token at all are all the same currency. */
    @Test
    public void currencyTokens() {
        String[] bodies = {
                "تم تنفيذ تحويل لحظي بمبلغ EGP 120.00 بتاريخ 14/10/2026 11:05 من حسابك 733*9025 "
                        + "الى سامي رقم مرجعي 1 الرصيد المتوفر EGP 1,080.00",
                "تم تنفيذ تحويل لحظي بمبلغ جم 120.00 بتاريخ 14-10-2026 11:05 من حسابك 733*9025 "
                        + "الى سامي رقم مرجعي 1 الرصيد المتوفر جم 1,080.00",
                "تم تنفيذ تحويل لحظي بمبلغ 120.00 بتاريخ 14.10.2026 11:05 من حسابك 733*9025 "
                        + "الى سامي رقم مرجعي 1 الرصيد المتوفر 1,080.00"
        };
        for (int i = 0; i < bodies.length; i++) {
            SmsParser.Result r = parser().parse("ArabBank", bodies[i]);
            assertNotNull(r);
            assertEquals(12000L, r.amountCents);
            assertEquals("out", r.direction);
        }
    }

    /** 733*9025, ********6621 and ending with#5071 all reduce to the last four digits. */
    @Test
    public void maskedAccountShapes() {
        SmsParser.Result a = parser().parse("ArabBank",
                "تم تنفيذ تحويل لحظي بمبلغ 12.00 بتاريخ 14/10/2026 11:05 من حسابك 733*9025 "
                        + "الى سامي رقم مرجعي 1 الرصيد المتوفر 1,080.00");
        assertNotNull(a);
        assertEquals("9025", a.cardLast4);
        SmsParser.Result b = parser().parse("CIB",
                "Your credit card ending with#5071 was charged for EGP 12.00 at SHOP on 05/11/26 "
                        + "at 18:20. Card available limit is EGP 1,000.00.");
        assertNotNull(b);
        assertEquals("5071", b.cardLast4);
        assertEquals("credit", b.cardType);
    }

    /** The hotline alone names the bank when the wording carries no other marker. */
    @Test
    public void hotlineIdentifiesBank() {
        String body = "يرجى العلم انه تم تنفيذ تحويل لحظي بمبلغ 77.00 جم "
                + "إلى حسابك المنتهي بـ ********6621 من SAMPLE برقم مرجعي 42 "
                + "بتاريخ 09-09-2026 09:30 للمزيد، برجاء الاتصال بـ 19666";
        SmsParser.Result r = parser().parse("+201000000000", body);
        assertNotNull(r);
        assertEquals("cib-arabic", r.patternId);
        assertEquals("in", r.direction);
    }

    /** A shop purchase still goes through the older amount/category rules. */
    @Test
    public void cardPurchaseStillParses() {
        String body = "CIB: Purchase of EGP 250.00 at NILE MART card 3390 on 14-10-2026";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(25000L, r.amountCents);
        assertEquals("", r.patternLabel);
    }

    /** Two card charges in the bank's own wording, kept as a regression: both used to fall into the unread pile. */
    @Test
    public void cibCardChargeAtShop() {
        String body = "Your credit card ending with#5071 using CIB Pay was charged for EGP 84.00 at "
                + "TESTMARKET QASR on 02/11/26 at 10:14. Card available limit is EGP 9912.55. "
                + "For more details, please visit https://cib.eg/mb";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull("a CIB card charge must parse, not fall into the unread pile", r);
        assertEquals(8400L, r.amountCents);
        assertEquals("5071", r.cardLast4);
        // The merchant comes back under the biller's own label, so this only checks it was read.
        assertTrue("merchant: " + r.merchant, r.merchant.length() > 0);
        // The full stop that ends the sentence used to be swallowed into the limit and lost it.
        assertEquals(991255L, r.availableLimitCents);
    }

    @Test
    public void cibCardChargeAtCodedMerchant() {
        String body = "Your credit card ending with#5071 using CIB Pay was charged for EGP 77.00 at "
                + "XZQWV testshop on 02/11/26 at 10:18. Card available limit is EGP 9859.15. "
                + "For more details, please visit https://cib.eg/mb";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(7700L, r.amountCents);
        assertEquals("5071", r.cardLast4);
        assertEquals("testshop", r.merchant);
    }

    /** A purchase names only the card's last four, so that is what a link has to remember. */
    @Test
    public void aCardTailLinksAnAccountAndSticks() {
        Context app = RuntimeEnvironment.getApplication();
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account bank = new Account(); bank.name = "حساب تجريبي"; bank.provider = "cib";
            db.saveAccount(bank);
            String body = "Purchase of EGP 250.00 at NILE MART card 3390 on 14-10-2026";
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", body, 1800000000000L, true));
            PendingExpense p = db.pendingList().get(0);
            assertEquals("3390", p.cardLast4);
            assertEquals("", p.account == null ? "" : p.account.trim());
            // Nothing carries the card yet, so nothing may be assumed.
            assertNull(db.smsAccount(p));
            db.attachCardTail(bank.id, "3390");
            assertNotNull(db.smsAccount(p));
            assertEquals(bank.id, db.smsAccount(p).id);
            // A second message on the same card finds it without being told again.
            String again = "Purchase of EGP 90.00 at NILE MART card 3390 on 15-10-2026";
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, parser(), "CIB", again, 1800000060000L, true));
            PendingExpense second = null;
            for (PendingExpense q : db.pendingList()) {
                if (q.amountCents == 9000L) second = q;
            }
            assertNotNull(second);
            assertEquals(bank.id, db.smsAccount(second).id);
        }
    }
}
