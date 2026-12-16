package eg.alaa.masareefy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * The keyword gate in front of the parser. The samples here are made up: an operator notice that
 * mentions a price, a bundle renewal, and the shapes a bank uses when money actually moves.
 */
@RunWith(RobolectricTestRunner.class)
public class SmsKeywordTest {

    private Context ctx() {
        return RuntimeEnvironment.getApplication();
    }

    @Test
    public void operatorBalanceNoticeIsNotAnExpense() {
        assertFalse(SmsSettings.matches(ctx(),
                "رصيدك الحالي 25.50 جنيه. للاستعلام اتصل بـ 555"));
    }

    @Test
    public void bundleRenewalIsNotAnExpense() {
        assertFalse(SmsSettings.matches(ctx(),
                "تم تجديد باقتك. باقتك فيها 200 ميجا و 100 دقيقة صالحة لمدة شهر"));
    }

    @Test
    public void bundleAdvertIsNotAnExpense() {
        assertFalse(SmsSettings.matches(ctx(),
                "عرض جديد من اتصالات: اشترك في الباقة بـ 30 جنيه واستمتع بـ 500 ميجا"));
    }

    @Test
    public void aCurrencyWordAloneDoesNotCount() {
        assertFalse(SmsSettings.matches(ctx(), "سعر الكيلو 40 جنيه في السوق"));
        assertFalse(SmsSettings.matches(ctx(), "EGP 250"));
    }

    @Test
    public void latinKeywordsSitOnBoundaries() {
        // "LE" must not match inside "available", and "offer" must not match inside "offered"
        assertFalse(SmsSettings.matches(ctx(), "Your available bundle is 200 minutes"));
    }

    @Test
    public void aBankPurchaseStillPasses() {
        assertTrue(SmsSettings.matches(ctx(), "Purchase of EGP 250.00 at NILE MART"));
    }

    @Test
    public void anArabicDebitStillPasses() {
        assertTrue(SmsSettings.matches(ctx(), "تم خصم 250.00 ج.م من بطاقتك رقم 3390"));
    }

    @Test
    public void aDebitWithABalanceTailStillPasses() {
        assertTrue(SmsSettings.matches(ctx(),
                "تم خصم 250 ج.م، رصيدك الحالي 1000 ج.م"));
    }

    @Test
    public void anOperatorNoticeThatAlsoSaysMoneyMovedStillPasses() {
        // A bundle charged to his line is a real expense, and the operator does say so.
        assertTrue(SmsSettings.matches(ctx(),
                "تم خصم 30 جنيه لتجديد الباقة"));
    }

    @Test
    public void emptyBodyIsNotAMatch() {
        assertFalse(SmsSettings.matches(ctx(), ""));
        assertFalse(SmsSettings.matches(ctx(), "   "));
    }

    @Test
    public void aSavedListLosesItsCurrencyWordsOnce() {
        Context c = ctx();
        List<String> saved = new ArrayList<String>();
        saved.add("EGP");
        saved.add("جنيه");
        saved.add("MYBANK");
        SmsSettings.save(c, saved);
        List<String> after = SmsSettings.keywords(c);
        assertFalse(after.contains("EGP"));
        assertFalse(after.contains("جنيه"));
        assertTrue(after.contains("MYBANK"));
        // his own word still works on its own
        assertTrue(SmsSettings.matches(c, "MYBANK: 250 charged"));
    }
}
