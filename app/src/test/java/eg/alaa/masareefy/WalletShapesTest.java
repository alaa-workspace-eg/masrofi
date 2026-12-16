package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The wallet receipts his inbox actually writes, in invented numbers: the same money written with a
 * full stop or a semicolon, with decimals or without, in Arabic or in English.
 */
@RunWith(RobolectricTestRunner.class)
public class WalletShapesTest {

    private final Application app = RuntimeEnvironment.getApplication();

    private SmsParser.Result parse(String body) {
        return SmsParser.from(app).parse("", body);
    }

    @Test
    public void aBalanceNoticeIsNeverATransaction() {
        SmsParser.Result r = parse("رصيد محفظتك الحالي120.50 جنيه؛ تاريخ العملية ‎05-12-2026 14:30 رقم العملية 123456.");
        assertNotNull(r);
        assertEquals("vodafone_wallet_balance", r.kind);
        assertEquals(12050L, r.balanceCents);
        assertEquals("a balance notice carries no amount to book", 0L, r.amountCents);

        SmsParser.Result other = parse("رصيد حسابك فى فودافون كاش الحالي 80.00 جنيه. تاريخ العملية ‎05-12-2026 09:15 رقم العملية 998877.");
        assertNotNull(other);
        assertEquals("vodafone_wallet_balance", other.kind);
        assertEquals(0L, other.amountCents);
    }

    @Test
    public void aRechargeWithoutDecimalsIsStillARecharge() {
        SmsParser.Result r = parse("تم شحن رصيد موبايلك ب 45 بنجاح وخصم 48 من محفظتك شاملة الضريبة; "
                + "رصيد حسابك في فودافون كاش الحالي 500.00. تابع كل مصروفاتك");
        assertNotNull(r);
        assertEquals("vodafone_wallet_topup", r.kind);
        assertEquals("out", r.direction);
        assertEquals("what left the wallet is the charged figure, tax included", 4800L, r.amountCents);
        assertEquals(50000L, r.balanceCents);
        assertEquals("فواتير", r.category);
    }

    @Test
    public void anIncomingTransferWithSemicolonsIsRead() {
        SmsParser.Result r = parse("تم استلام مبلغ 250.00 جنيه من رقم 01000000000؛ المسجل بإسم محمد أحمد "
                + "تاريخ العملية ‎05-12-2026 14:30 رقم العملية 123456.");
        assertNotNull(r);
        assertEquals("vodafone_wallet_credit", r.kind);
        assertEquals("in", r.direction);
        assertEquals(25000L, r.amountCents);
        assertEquals("01000000000", r.counterpartyPhone);
    }

    @Test
    public void anOutgoingTransferKeepsItsFee() {
        SmsParser.Result r = parse("تم تحويل 100.00 جنيه لرقم 01000000000. مصاريف الخدمة 2.50 جنيه. "
                + "رصيد محفظتك الحالي 400.00. استخدم خدمات فودافون كاش");
        assertNotNull(r);
        assertEquals("vodafone_wallet_debit", r.kind);
        assertEquals("out", r.direction);
        assertEquals(10000L, r.amountCents);
        assertEquals(250L, r.feeCents);
    }

    @Test
    public void cashOutOfTheWalletAndAPaymentToAMerchantAreBothSpending() {
        SmsParser.Result withdraw = parse("تم سحب مبلغ 300.00 جنيه من محفظة فودافون كاش؛ "
                + "رصيد حسابك الحالي 100.00 جنيه. تاريخ العملية ‎05-12-2026 18:00؛ رقم العملية 5555.");
        assertNotNull(withdraw);
        assertEquals("vodafone_wallet_withdraw", withdraw.kind);
        assertEquals("out", withdraw.direction);
        assertEquals(30000L, withdraw.amountCents);

        SmsParser.Result pay = parse("تم دفع 75.00 جنيه بنجاح لمتجر تجريبي ; تاريخ العملية ‎05-12-2026 12:00 رقم العملية 7777.");
        assertNotNull(pay);
        assertEquals("vodafone_wallet_payment", pay.kind);
        assertEquals("out", pay.direction);
        assertEquals(7500L, pay.amountCents);
        assertEquals("متجر تجريبي", pay.merchant);
    }

    @Test
    public void theEnglishReceiptIsReadToo() {
        SmsParser.Result r = parse("May 05, 2026 2:30:00 PM: Received EGP50 from 00201000000000 "
                + "to Mobile Account Number 0842. Ref: 123456 Available Balance: 500.00");
        assertNotNull(r);
        assertEquals("vodafone_wallet_credit", r.kind);
        assertEquals("in", r.direction);
        assertEquals(5000L, r.amountCents);
        assertEquals("01000000000", r.counterpartyPhone);
    }

    @Test
    public void anEtisalatRechargeIsAirTimeSpending() {
        SmsParser.Result r = parse("تم شحن 45.00ج.م لرقم 01000000000 من محفظة اتصالات كاش .");
        assertNotNull(r);
        assertEquals("wallet_recharge", r.kind);
        assertEquals("out", r.direction);
        assertEquals(4500L, r.amountCents);
        assertEquals("فواتير", r.category);
    }

    @Test
    public void anEtisalatDepositIsACreditThatAsksItsNature() {
        SmsParser.Result r = parse("تم إيداع مبلغ 100.00 في حسابك بنجاح من رقم حساب 1234 المسجل باسم محمد أحمد");
        assertNotNull(r);
        assertEquals("wallet_deposit", r.kind);
        assertEquals("in", r.direction);
        assertEquals(10000L, r.amountCents);
    }

    @Test
    public void aBalanceOnItsOwnIsNeverATransaction() {
        SmsParser.Result r = parse("رصيدك الحالي 1000.00 جنيه، شكرا لاستخدامك خدماتنا");
        assertNotNull(r);
        assertEquals("vodafone_wallet_balance", r.kind);
        assertEquals("a balance is never booked as spending", 0L, r.amountCents);
        assertTrue(SmsSettings.unknownFinancial("حسابك اتسحب منه 250 جنيه يوم 5 ديسمبر"));
    }
}
