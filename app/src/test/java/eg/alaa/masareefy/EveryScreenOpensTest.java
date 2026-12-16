package eg.alaa.masareefy;

import android.app.Activity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Every screen in the manifest has to open without throwing. This is not an install proof;
 * it is the cheapest honest proof that the build he is about to receive does not crash on
 * the way into a screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EveryScreenOpensTest {

    private static final Class<?>[] SCREENS = {
            MainActivity.class,
            AddActivity.class,
            TransactionsActivity.class,
            AccountsActivity.class,
            CategoryActivity.class,
            SettingsActivity.class,
            SmsSettingsActivity.class,
            ScanActivity.class,
            ReadBankSmsActivity.class,
            LibraryActivity.class,
            PlanActivity.class,
            PlanFormActivity.class,
            GoalFormActivity.class,
            PaymentsActivity.class,
            SubscriptionsActivity.class,
            SubscriptionPickerActivity.class,
            InstallmentsActivity.class,
            InstallmentDetailActivity.class,
            CardActivity.class,
            CardDetailActivity.class,
            CycleActivity.class,
            IncomeActivity.class,
            RecurringActivity.class,
            BackupActivity.class,
            ReceiptsActivity.class,
            HarvestActivity.class,
            CalendarActivity.class,
            RoscaActivity.class,
            LoansActivity.class,
    };

    @Test
    public void everyScreenOpens() {
        // A real card and plan first, so the two detail screens open the way he opens them.
        android.app.Application app = org.robolectric.RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);
        Card k = new Card();
        k.name = "CIB";
        k.limitCents = 2000000;
        k.closingDay = 25;
        k.dueDay = 20;
        long cardId = db.insertCard(k);
        Installment in = new Installment();
        in.cardId = cardId;
        in.name = "test plan";
        in.totalCents = 1800000;
        in.payments = 18;
        in.firstDueAt = System.currentTimeMillis();
        long instId = db.insertInstallment(in);
        db.close();

        java.util.Map<Class<?>, android.content.Intent> extras =
                new java.util.HashMap<Class<?>, android.content.Intent>();
        extras.put(InstallmentDetailActivity.class, new android.content.Intent(app,
                InstallmentDetailActivity.class).putExtra(
                InstallmentDetailActivity.EXTRA_INSTALLMENT_ID, instId));
        extras.put(CardDetailActivity.class, new android.content.Intent(app,
                CardDetailActivity.class).putExtra(CardDetailActivity.EXTRA_CARD_ID, cardId));

        List<String> broken = new ArrayList<String>();
        for (Class<?> screen : SCREENS) {
            try {
                android.content.Intent i = extras.get(screen);
                Activity a = i == null
                        ? (Activity) Robolectric.buildActivity((Class) screen).setup().get()
                        : (Activity) Robolectric.buildActivity((Class) screen, i).setup().get();
                if (a.isFinishing()) {
                    broken.add(screen.getSimpleName() + " (finished itself on open)");
                }
            } catch (Throwable t) {
                broken.add(screen.getSimpleName() + ": " + t.getClass().getSimpleName()
                        + " " + String.valueOf(t.getMessage()));
            }
        }
        // The opening screen leaves on purpose, so prove it starts and does not throw.
        try {
            Activity splash = (Activity) Robolectric.buildActivity(SplashActivity.class).setup().get();
            if (splash == null) {
                broken.add("SplashActivity (never started)");
            }
        } catch (Throwable t) {
            broken.add("SplashActivity: " + t.getClass().getSimpleName());
        }
        if (!broken.isEmpty()) {
            StringBuilder sb = new StringBuilder("screens that did not open:");
            for (String b : broken) {
                sb.append("\n - ").append(b);
            }
            throw new AssertionError(sb.toString());
        }
    }
}
