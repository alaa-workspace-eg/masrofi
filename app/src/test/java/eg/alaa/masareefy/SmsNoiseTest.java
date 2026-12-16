package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * What must never become a transaction. Every wording here is invented; the shapes are the ones his
 * inbox actually sends: codes, activation, wallet setup, fraud warnings and adverts full of money.
 */
@RunWith(RobolectricTestRunner.class)
public class SmsNoiseTest {

    private final Application app = RuntimeEnvironment.getApplication();

    private boolean rejected(String body) {
        return SmsNoise.rejected(body);
    }

    private SmsParser.Result parse(String body) {
        return SmsParser.from(app).parse("", body);
    }

    @Test
    public void oneTimeCodesAndPinsAreNeverMoney() {
        assertTrue(rejected("Your One Time Password is 123456"));
        assertTrue(rejected("your OTP is 654321"));
        assertTrue(rejected("كود التحقق الخاص بك هو 998877"));
        assertTrue(rejected("الرقم السري لماكينة ATM هو 4321، صالح للاستخدام لمرة واحدة فقط"));
        assertNull(parse("Your One Time Password is 123456"));
    }

    @Test
    public void activationAndWalletSetupAreNotTransactions() {
        assertTrue(rejected("تم تفعيل بطاقتك # **1234 بنجاح. يمكنك اختيار الرقم السري للبطاقة"));
        assertTrue(rejected("تم اختيار رقم سري لبطاقتك 1234، يرجى عدم مشاركة البيانات"));
        assertTrue(rejected("عميلنا العزيز، تم إضافة بطاقتك المنتهية برقم 1234 بنجاح على محفظة الهاتف"));
        assertTrue(rejected("عميلنا العزيز، تم حذف بطاقتك المنتهية بـ 1234 من المحفظة"));
        assertTrue(rejected("عميلنا العزيز بناءا على طلبكم لقد تم الغاء بطاقتك الائتمانية رقم 1234"));
    }

    @Test
    public void fraudWarningsAreNotTransactions() {
        assertTrue(rejected("عميلنا العزيز، لا تشارك بيانات بطاقتك مع أي شخص، لحماية حساباتك من الاحتيال"));
        assertTrue(rejected("عميلنا العزيز، بنفكرك بأن البنك لن يطلب منك أبدًا مشاركة أرقامك"));
    }

    @Test
    public void cashbackAndBundleAdvertsAreNotTransactions() {
        assertTrue(rejected("لحد 500 جنيه كاش باك و ممكن تكسب 50.00 جنيه أسبوعيا و هدايا تانيه كتير"));
        assertTrue(rejected("باقتك خلصت، جدد باقتك بـ50 جنيه واستمتع بعرض جديد"));
        assertTrue(rejected("احصل على عائد يصل إلى 22% سنويًا على وديعة لأجل 12 شهرًا تبدأ من 1000 جم"));
        assertTrue(rejected("بنفكرك إن فاضل 3 أيام على السحب الجاي. اربط شهادة الدهب دلوقتي"));
        assertTrue(rejected("مبروك كسبت 5 وحدة تستخدمها دقائق لفودافون و ميجابيتس"));
        assertNull(parse("لحد 500 جنيه كاش باك و ممكن تكسب 50.00 جنيه أسبوعيا"));
    }

    @Test
    public void aRealMovementIsNeverMistakenForNoise() {
        assertFalse(rejected("تم خصم 250.00 جنيه من بطاقتك المنتهية بـ 1234"));
        assertFalse(rejected("تم استلام مبلغ 300.00 جنيه من رقم 01000000000"));
        assertFalse(rejected("تم شحن 45.00ج.م لرقم 01000000000 من محفظة اتصالات كاش"));
        // A cashback he actually won is money that arrived, not an offer.
        assertFalse(rejected("مبروك! كسبت 5 جنيه كاش باك على المحفظة!"));
    }
}
