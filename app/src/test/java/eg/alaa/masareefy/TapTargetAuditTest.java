package eg.alaa.masareefy;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/**
 * Walks every visible, enabled, clickable view on a screen and reports what pressing it does.
 * A view that is clickable but starts nothing and shows no dialog is a dead tap target.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class TapTargetAuditTest {

    private List<View> clickables(View root) {
        List<View> out = new ArrayList<View>();
        collect(root, out);
        return out;
    }

    private void collect(View v, List<View> out) {
        if (v == null) {
            return;
        }
        if (v.getVisibility() == View.VISIBLE && v.isEnabled() && v.isClickable()) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), out);
            }
        }
    }

    private String name(View v) {
        int id = v.getId();
        if (id == View.NO_ID) {
            return v.getClass().getSimpleName() + "(no id)";
        }
        try {
            return v.getResources().getResourceEntryName(id);
        } catch (Exception e) {
            return "id:" + id;
        }
    }

    private void audit(String screen, Activity a) {
        StringBuilder sb = new StringBuilder("\n=== " + screen);
        List<View> views = clickables(a.getWindow().getDecorView());
        for (View v : views) {
            String result;
            try {
                v.performClick();
                Intent next = Shadows.shadowOf(a).getNextStartedActivity();
                if (next != null && next.getComponent() != null) {
                    result = "-> " + next.getComponent().getClassName();
                } else {
                    result = "no navigation";
                }
            } catch (Throwable t) {
                result = "THREW " + t.getClass().getSimpleName();
            }
            sb.append("\n  ").append(name(v)).append(" | listener=")
                    .append(v.hasOnClickListeners()).append(" | ").append(result);
        }
        System.out.println("AUDIT" + sb);
    }

    @Test
    public void auditHome() {
        Application app = RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);
        Account cash = new Account();
        cash.name = "cash";
        cash.balanceCents = 185000;
        db.saveAccount(cash);
        Card k = new Card();
        k.name = "CIB";
        k.limitCents = 2000000;
        k.closingDay = 25;
        k.dueDay = 20;
        long cardId = db.insertCard(k);
        java.util.Calendar d = java.util.Calendar.getInstance();
        d.add(java.util.Calendar.MONTH, -3);
        Installment in = new Installment();
        in.cardId = cardId;
        in.name = "plan";
        in.totalCents = 1800000;
        in.payments = 18;
        in.firstDueAt = d.getTimeInMillis();
        db.insertInstallment(in);
        db.close();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        audit("home", a);
    }

    @Test
    public void auditAccounts() {
        Application app = RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);
        Account cash = new Account();
        cash.name = "cash";
        cash.balanceCents = 185000;
        db.saveAccount(cash);
        db.close();
        AccountsActivity a = Robolectric.buildActivity(AccountsActivity.class).setup().get();
        audit("accounts", a);
    }

    @Test
    public void auditEntry() {
        AddActivity a = Robolectric.buildActivity(AddActivity.class).setup().get();
        audit("entry", a);
    }
}
