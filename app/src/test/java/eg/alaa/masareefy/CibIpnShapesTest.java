package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Three CIB wordings that used to be booked wrongly or not at all: an instant transfer the bank
 * did not carry out, a debit-card purchase at a merchant, and an instant-network debit.
 *
 * Every name, card, amount, reference and date below is invented. The sentences keep only the
 * bank's own wording, which is what the rules match on.
 */
@RunWith(RobolectricTestRunner.class)
public class CibIpnShapesTest {

    private SmsParser parser() {
        Context ctx = RuntimeEnvironment.getApplication();
        return SmsParser.from(ctx);
    }

    /** The bank says it did not run: no expense, no income, and nothing to review. */
    @Test
    public void transferNotExecutedIsNeverATransaction() {
        String body = "عميلنا العزيز، يرجى العلم أن عملية التحويل التي تمت عبر خدمات الإنترنت البنكية"
                + " من حساب ********1111 بـ EGP4800.00 فى 09-04-2026 16:20 إلى SAMPLE NAME"
                + " برقم مرجعي FT26SAMPLE01 لم يتم تنفيذها لحظيًا من خلال شبكة المدفوعات اللحظية (IPN)"
                + "  وقد تم رد المبلغ إلى حسابكم.";
        assertNull(parser().parse("CIB", body));
    }

    /** A refused card transaction carries an amount and a card, and still never happened. */
    @Test
    public void refusedCardTransactionIsNeverATransaction() {
        String body = "لقد تم رفض المعاملة من SAMPLE STORE على بطاقتكم الائتمانية المنتهية بـ#"
                + " بقيمة 178.40 EGP لعدم كفاية رصيد البطاقة. المبلغ المتاح للاستخدام هو 780.25 جم.";
        assertNull(parser().parse("CIB", body));
    }

    /** A debit-card purchase at a shop: money out, the shop, the clock and the balance after it. */
    @Test
    public void debitCardPurchaseAtMerchant() {
        String body = "تم خصم مبلغ  EGP 178.40 من بطاقة الخصم المباشر المنتهية بـ **4242 عند"
                + " Sample Store في 03/02/26 10:15 ، الرصيد المتاح 780.25 EGP";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(17840L, r.amountCents);
        assertEquals("out", r.direction);
        assertEquals("4242", r.cardLast4);
        assertEquals("debit", r.cardType);
        assertEquals(78025L, r.balanceCents);
        assertTrue(r.merchant.toLowerCase().contains("sample"));
        assertTrue(r.hasTime);
        assertTrue(r.happenedAt > 0);
        assertFalse(r.category.length() == 0);
    }

    /** Cash a merchant sent back over the instant network: money in, not a purchase. */
    @Test
    public void instantCashRefundIsIncome() {
        String body = "يرجى العلم انه تم تنفيذ معاملة استرداد نقدي من خلال شبكة المدفوعات اللحظية"
                + " من التاجر Sample Shop بمبلغ 137.90 جم إلى حسابك المنتهي بـ ********1111"
                + " برقم مرجعي z9y8x7w6 بتاريخ 11-05-2026 08:45 للمزيد، برجاء الاتصال بـ 19666";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(13790L, r.amountCents);
        assertEquals("in", r.direction);
        assertEquals("refund", r.kind);
        assertEquals("مرتجع", r.category);
        assertEquals("z9y8x7w6", r.reference);
        assertEquals("1111", r.cardLast4);
        assertTrue(r.hasTime);
    }

    /** A debit over the instant network from internet banking: money out, with its reference. */
    @Test
    public void instantNetworkDebitFromInternetBanking() {
        String body = "يرجى العلم أنه تم خصم مبلغ EGP 84.25 من حساب ********1111 عبر شبكة المدفوعات"
                + " اللحظية (IPN) من خلال خدمات الإنترنت البنكية بتاريخ 22-06-2026 19:05 إلى SAMPLE NAME"
                + " برقم مرجعي IPN26SAMPLE2 للمزيد، يرجي الاتصال بـ 19666.";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(8425L, r.amountCents);
        assertEquals("out", r.direction);
        assertEquals("instant_transfer_debit", r.kind);
        assertEquals("IPN26SAMPLE2", r.reference);
        assertEquals("1111", r.cardLast4);
        assertEquals("إنستاباي", r.method);
        assertTrue(r.hasTime);
    }

    /** A cash-machine movement the bank adds to the card: money out, with the limit after it. */
    @Test
    public void cashMachineMovementAddedToCard() {
        String body = "تم اضافة المعاملة من TEST ATM77310 بقيمة 260.00 EGP إلى بطاقتك المنتهية بـ **4242 ."
                + " الرصيد المتاح EGP 512.40";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(26000L, r.amountCents);
        assertEquals("out", r.direction);
        assertEquals("4242", r.cardLast4);
        assertEquals("credit", r.cardType);
        assertEquals("سحب نقدي", r.category);
        assertEquals(51240L, r.availableLimitCents);
    }

    /** The same wording at a shop: money out, and the card's limit is not money he has. */
    @Test
    public void merchantMovementAddedToCard() {
        String body = "تم اضافة المعاملة من SAMPLE MART7 بقيمة 42.75 EGP إلى بطاقتك المنتهية بـ **4242 ."
                + " الرصيد المتاح EGP 512.40";
        SmsParser.Result r = parser().parse("CIB", body);
        assertNotNull(r);
        assertEquals(4275L, r.amountCents);
        assertEquals("out", r.direction);
        assertEquals(51240L, r.availableLimitCents);
        assertTrue(r.merchant.length() > 0);
    }

    /** The wallet receipt that also carries an advert must still book the money that arrived. */
    @Test
    public void walletReceiptWithAdvertTailStillBooks() {
        String body = "تم استلام مبلغ 1800.0 جنيه من رقم 01000000000؛ تاريخ العملية 12-10-22 18:56"
                + " رقم العملية 009988776655.وفر 50% من مصاريف المدارس و الجامعات هيرجعولك كاش باك"
                + " بحد اقصي 100 جنيه لما تدفع بفودافون كاش. تطبق الشروط http://vf.eg/vfcash";
        SmsParser.Result r = parser().parse("VodafoneCash", body);
        assertNotNull(r);
        assertEquals(180000L, r.amountCents);
        assertEquals("in", r.direction);
    }
}
