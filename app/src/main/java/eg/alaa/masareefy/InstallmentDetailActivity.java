package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** One installment: what is due next, how much is left, and every payment recorded so far. */
public class InstallmentDetailActivity extends Activity {

    public static final String EXTRA_INSTALLMENT_ID = "installment_id";

    private ExpenseDb db;
    private Installment in;
    private Card card;
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("d MMM yyyy", new Locale("ar", "EG"));

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_installment_detail);
        Fonts.load(this);
        db = new ExpenseDb(this);
        long id = getIntent().getLongExtra(EXTRA_INSTALLMENT_ID, 0L);
        in = db.installment(id);
        if (in == null) {
            finish();
            return;
        }
        card = db.card(in.cardId);
        findViewById(R.id.d_record).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmPayment();
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.d_monthly));
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        InstallmentEngine.apply(this);
        render();
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void render() {
        Calendar today = Calendar.getInstance();
        int paid = Cards.paidCount(in, today);
        long monthly = Cards.monthly(in);
        long remaining = Cards.remaining(in, today);
        long paidAmount = in.totalCents - remaining;

        ((TextView) findViewById(R.id.d_avatar)).setText(
                card == null || card.name.length() == 0 ? "؟" : card.name.substring(0, 1));
        ((TextView) findViewById(R.id.d_bank)).setText(
                (card == null ? "" : card.name + " · ") + in.name);
        ((TextView) findViewById(R.id.d_monthly)).setText(
                getString(R.string.installment_amount_line, Fmt.money(monthly)) + " " + getString(R.string.monthly_suffix));

        TextView dueChip = (TextView) findViewById(R.id.d_due_chip);
        if (paid >= in.payments) {
            dueChip.setText(R.string.installment_done);
        } else {
            Calendar due = Cards.nextDue(in, today);
            int days = InstallmentsActivity.daysUntil(due, today);
            dueChip.setText(days <= 0 ? getString(R.string.due_today) : Fmt.count(InstallmentDetailActivity.this, R.string.due_in, days));
        }

        ((TextView) findViewById(R.id.d_stat_monthly)).setText(
                getString(R.string.installment_amount_line, Fmt.money(monthly)));
        // Twelve of the monthly, from what he entered when he made the plan.
        ((TextView) findViewById(R.id.d_stat_year)).setText(
                getString(R.string.installment_amount_line, Fmt.money(monthly * 12)));
        ((TextView) findViewById(R.id.d_stat_paid)).setText(
                getString(R.string.installment_amount_line, Fmt.money(paidAmount)));
        // المتبقي is his figure: empty until he records a payment against the plan.
        ((TextView) findViewById(R.id.d_stat_remaining)).setText(
                in.remainingCents < 0 ? ""
                        : getString(R.string.installment_amount_line, Fmt.money(in.remainingCents)));

        Calendar next = paid >= in.payments ? null : Cards.nextDue(in, today);
        ((TextView) findViewById(R.id.d_next_row)).setText(
                next == null ? getString(R.string.installment_done)
                        : getString(R.string.detail_next, dayFmt.format(next.getTime())));
        ((TextView) findViewById(R.id.d_category_row)).setText(
                getString(R.string.detail_category, getString(R.string.installment_category)));
        ((TextView) findViewById(R.id.d_account_row)).setText(
                getString(R.string.detail_account, card == null ? "-" : card.name));
        ((TextView) findViewById(R.id.d_reminder_row)).setText(
                getString(R.string.detail_reminder, in.remindDays));
        Calendar started = Calendar.getInstance();
        started.setTimeInMillis(in.firstDueAt);
        ((TextView) findViewById(R.id.d_started_row)).setText(
                getString(R.string.detail_started, dayFmt.format(started.getTime())));
        ((TextView) findViewById(R.id.d_count_row)).setText(
                Fmt.count(InstallmentDetailActivity.this, R.string.detail_count, Math.min(paid + 1, in.payments), in.payments));

        LinearLayout history = (LinearLayout) findViewById(R.id.d_history_box);
        history.removeAllViews();
        List<long[]> charges = db.installmentCharges(in.id);
        findViewById(R.id.d_history_empty).setVisibility(charges.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = charges.size() - 1; i >= 0; i--) {
            long[] row = charges.get(i);
            View v = LayoutInflater.from(this).inflate(R.layout.row_payment, history, false);
            ((TextView) v.findViewById(R.id.pay_date)).setText(
                    Fmt.count(InstallmentDetailActivity.this, R.string.payment_row, i + 1, dayFmt.format(new Date(row[0]))));
            ((TextView) v.findViewById(R.id.pay_amount)).setText(
                    getString(R.string.installment_amount_line, Fmt.money(row[1])));
            Fonts.markBold((TextView) v.findViewById(R.id.pay_amount));
            Fonts.apply(v);
            history.addView(v);
        }
        ((TextView) findViewById(R.id.d_footer)).setText(getString(R.string.installments_footer,
                charges.size(), in.payments, Fmt.money(paidAmount), Fmt.money(in.totalCents)));
    }

    private void confirmPayment() {
        Calendar today = Calendar.getInstance();
        int paid = Cards.paidCount(in, today);
        if (paid >= in.payments) {
            toast(getString(R.string.installment_done));
            return;
        }
        long amount = paid == in.payments - 1 ? Cards.lastPayment(in) : Cards.monthly(in);
        Calendar due = Cards.nextDue(in, today);
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.record_payment)
                .setMessage(getString(R.string.confirm_payment_body,
                        Fmt.money(amount), dayFmt.format(due.getTime())))
                .setPositiveButton(R.string.record_payment, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        recordNextPayment();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.show();
        Dialogs.style(dlg, false);
    }

    private void recordNextPayment() {
        Calendar today = Calendar.getInstance();
        int paid = Cards.paidCount(in, today);
        if (paid >= in.payments) {
            toast(getString(R.string.installment_done));
            return;
        }
        InstallmentEngine.payNext(db, in, card, getString(R.string.installment_category),
                getString(R.string.method_credit));
        toast(getString(R.string.payment_recorded));
        render();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
