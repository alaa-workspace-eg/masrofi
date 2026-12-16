package eg.alaa.masareefy;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG")
public class MoneyColorTest {
    @Test public void keepsTransferAndPaymentNeutralEvenWhenIncoming() {
        Expense e = new Expense();
        e.direction = "in";
        assertEquals(R.color.money_income, MoneyColor.role(e));
        e.kind = "transfer";
        assertEquals(R.color.ink_text, MoneyColor.role(e));
        e.direction = "out";
        e.kind = "card_payment";
        assertEquals(R.color.ink_text, MoneyColor.role(e));
        e.kind = "transfer_fee";
        assertEquals(R.color.money_expense, MoneyColor.role(e));
    }

    @Test public void budgetCautionStartsAtEightyPercentAndOverStartsAboveCap() {
        assertEquals(R.color.budget_safe, Ring.tone(7999, 10000));
        assertEquals(R.color.budget_near, Ring.tone(8000, 10000));
        assertEquals(R.color.budget_near, Ring.tone(10000, 10000));
        assertEquals(R.color.warning_mark, Ring.tone(10001, 10000));
        assertEquals(R.color.budget_safe, Ring.tone(10000, 0));
    }
}
