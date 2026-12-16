package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** One card: the figures he trusts (available limit, next statement) plus its installments. */
public class CardDetailActivity extends Activity {

    public static final String EXTRA_CARD_ID = "card_id";

    private ExpenseDb db;
    private Card card;
    private InstallmentAdapter adapter;
    private TextView limitValue;
    private TextView availableValue;
    private TextView usedValue;
    private TextView dueValue;
    private TextView datesValue;
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("d MMM", new Locale("ar", "EG"));

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_card_detail);
        Fonts.load(this);
        db = new ExpenseDb(this);
        long cardId = getIntent().getLongExtra(EXTRA_CARD_ID, 0L);
        card = db.card(cardId);
        if (card == null) {
            finish();
            return;
        }
        ((TextView) findViewById(R.id.card_title)).setText(card.name);
        limitValue = (TextView) findViewById(R.id.card_limit_value);
        availableValue = (TextView) findViewById(R.id.card_available_value);
        usedValue = (TextView) findViewById(R.id.card_used_value);
        dueValue = (TextView) findViewById(R.id.card_due_value);
        datesValue = (TextView) findViewById(R.id.card_dates);

        ListView list = (ListView) findViewById(R.id.installments_list);
        adapter = new InstallmentAdapter();
        list.setAdapter(adapter);
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                confirmDeleteInstallment(adapter.items.get(pos));
                return true;
            }
        });
        findViewById(R.id.btn_add_installment).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showInstallmentDialog();
            }
        });
        findViewById(R.id.btn_pay).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPaymentDialog();
            }
        });
        findViewById(R.id.btn_edit_cycle).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCycleDialog();
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.card_title));
        Fonts.markBold(limitValue);
        Fonts.markBold(availableValue);
        Fonts.markBold(usedValue);
        Fonts.markBold(dueValue);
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

    /** The three days the bank set for this card, changeable here when the bank moves them. */
    private void showCycleDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_card_cycle, null);
        final EditText start = (EditText) view.findViewById(R.id.cycle_start_input);
        final EditText closing = (EditText) view.findViewById(R.id.cycle_closing_input);
        final EditText due = (EditText) view.findViewById(R.id.cycle_due_input);
        start.setText(Fmt.digits(String.valueOf(card.startDay)));
        closing.setText(Fmt.digits(String.valueOf(card.closingDay)));
        due.setText(Fmt.digits(String.valueOf(card.dueDay)));
        start.setSelectAllOnFocus(true);
        closing.setSelectAllOnFocus(true);
        due.setSelectAllOnFocus(true);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.card_cycle_title)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                int sd = dayOf(start.getText().toString());
                                int cd = dayOf(closing.getText().toString());
                                int dd = dayOf(due.getText().toString());
                                if (sd == 0 || cd == 0 || dd == 0) {
                                    toast(getString(R.string.bad_input));
                                    return;
                                }
                                card.startDay = sd;
                                card.closingDay = cd;
                                card.dueDay = dd;
                                db.updateCard(card);
                                toast(getString(R.string.card_cycle_saved));
                                dlg.dismiss();
                                render();
                            }
                        });
            }
        });
        dlg.show();
    }

    /** 1..31 from a box that may hold Arabic-Indic digits, or 0 when it is not a day. */
    private static int dayOf(String raw) {
        String latin = Fmt.latin(raw == null ? "" : raw).trim();
        if (latin.length() == 0) {
            return 0;
        }
        try {
            int d = Integer.parseInt(latin);
            return d >= 1 && d <= 31 ? d : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void render() {
        Calendar today = Calendar.getInstance();
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("money_colour_preview", false)) {
            today = MoneyColourProof.cardDay();
        }
        List<Installment> ins = db.installments(card.id);
        long outstanding = Cards.outstanding(ins, today);
        long available = db.cardAvailable(card.accountId, Cards.available(card, outstanding));
        Calendar closing = Cards.nextClosing(card, today);
        Calendar opened = Cards.cycleOpen(card, closing);
        Calendar dueDate = Cards.dueFor(card, closing);
        long statement = Cards.statementAmount(ins, closing, today);
        long paidThisCycle = db.cardPaymentsSince(card.id, Cards.lastClosing(card, today).getTimeInMillis());
        // Purchases on the card are counted apart from the installments, and the statement is both.
        String mask = Cards.maskOf(db, card);
        long purchases = db.creditPurchasesSince(mask, opened.getTimeInMillis());
        long due = Cards.dueNow(statement + purchases, paidThisCycle);

        limitValue.setText(getString(R.string.installment_amount_line, Fmt.money(card.limitCents)));
        availableValue.setText(getString(R.string.installment_amount_line, Fmt.money(available)));
        usedValue.setText(getString(R.string.installment_amount_line, Fmt.money(outstanding)));
        // «المستحق في الكشف القادم» was the same money as «قادم» under a second name, so the two
        // figures are gone: the bar above carries each amount with the day it is due on.
        dueValue.setText(getString(R.string.installment_amount_line, Fmt.money(due)));
        dueValue.setVisibility(View.GONE);
        View dueLabel = findViewById(R.id.card_due_label);
        if (dueLabel != null) {
            dueLabel.setVisibility(View.GONE);
        }
        // The closing and due dates used to sit on one line here. Each amount now carries its own
        // due date under the bar, so the line was a second copy of the same two dates.
        datesValue.setVisibility(View.GONE);
        ((TextView) findViewById(R.id.card_period)).setText(getString(R.string.card_period_line,
                dayFmt.format(opened.getTime()), dayFmt.format(closing.getTime())));

        // The bar reads the card the way a statement does: what the closed statement already
        // charged on the right, what the open cycle will add on the left. Red only when the day the
        // closed statement was due has passed with nothing paid against it.
        Calendar lastClose = Cards.lastClosing(card, today);
        long closedPurchases = db.creditPurchasesBetween(mask,
                Cards.cycleOpen(card, lastClose).getTimeInMillis(), lastClose.getTimeInMillis());
        long openPurchases = db.creditPurchasesSince(mask, lastClose.getTimeInMillis());
        Calendar closedDue = Cards.dueFor(card, lastClose);
        Calendar openDue = Cards.dueFor(card, closing);
        Cards.Split split = Cards.split(ins, closedPurchases, openPurchases, paidThisCycle,
                lastClose, closedDue, today);
        // The line under the cycle is the breakdown of «قادم» itself, so its parts add up to the
        // number on the left of the bar rather than to a second total under a different name.
        ((TextView) findViewById(R.id.card_split)).setText(getString(R.string.card_split_line,
                Fmt.money(split.openInstallments), Fmt.money(openPurchases), Fmt.money(split.next)));
        String closedDetail = getString(R.string.card_closed_body,
                dayFmt.format(Cards.cycleOpen(card, lastClose).getTime()),
                dayFmt.format(lastClose.getTime()),
                Fmt.money(split.closedInstallments), Fmt.money(closedPurchases),
                Fmt.money(paidThisCycle), Fmt.money(split.due));
        BankCardStatement bank = db.cardStatement(card, lastClose);
        paintBar(split, dayFmt.format(closedDue.getTime()), dayFmt.format(openDue.getTime()), closedDetail, bank);

        TextView paidView = (TextView) findViewById(R.id.card_paid);
        paidView.setText(getString(R.string.card_paid_line, Fmt.money(paidThisCycle)));
        paidView.setVisibility(paidThisCycle > 0 ? View.VISIBLE : View.GONE);
        adapter.setItems(ins);
    }

    /** The two-part bar: مستحق on the right, قادم on the left, and the red case when it is late. */
    private void paintBar(Cards.Split split, String dueOn, String nextOn, String closedDetail, BankCardStatement bank) {
        LinearLayout box = (LinearLayout) findViewById(R.id.card_bar);
        if (box == null) {
            return;
        }
        box.removeAllViews();
        if (bank != null) {
            box.setVisibility(View.VISIBLE);
            Ui.add(box, Ui.strong(this, getString(R.string.card_statement_title)), 0);
            Ui.add(box, Ui.line(this, getString(R.string.card_statement_amounts, Fmt.money(bank.total),
                    Fmt.money(bank.minimum), bank.shownDate()), 14, getColor(R.color.ink_text)), 3);
            if (split.next > 0) Ui.add(box, Ui.muted(this,
                    getString(R.string.card_estimated_next, Fmt.money(split.next), nextOn)), 5);
            Fonts.apply(box);
            return;
        }
        long total = split.due + split.next;
        if (total <= 0) {
            box.setVisibility(View.GONE);
            return;
        }
        box.setVisibility(View.VISIBLE);

        int dueColor = split.overdue
                ? getColor(R.color.warning_mark) : getColor(R.color.accent);
        int nextColor = getColor(R.color.accent_soft);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        track.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(14)));
        if (split.due > 0) {
            track.addView(segment(dueColor), new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, (float) split.due));
        }
        if (split.next > 0) {
            track.addView(segment(nextColor), new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, (float) split.next));
        }
        box.addView(track);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        labels.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        labels.setLayoutParams(lp);
        // Each amount carries the day it is due on: without the date, «مستحق» and «قادم» are two
        // numbers with no way to tell which one he has to find money for first.
        labels.addView(side(getString(split.overdue ? R.string.card_bar_late : R.string.card_bar_due,
                        Fmt.money(split.due)), dueOn, split.overdue
                        ? getColor(R.color.warning_text)
                        : getColor(R.color.ink_text), closedDetail, split.overdue),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(side(getString(R.string.card_bar_next, Fmt.money(split.next)), nextOn,
                        getColor(R.color.ink_text), null, false),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(labels);
        Ui.add(box, Ui.muted(this, getString(R.string.card_estimate_note)), 5);
        Fonts.apply(box);
    }

    /** One side of the bar: the amount, and under it the day that amount is due on. */
    private LinearLayout side(String amount, String date, int color, final String detail, boolean warning) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView a = new TextView(this);
        a.setText(amount);
        a.setTextSize(13);
        a.setTextColor(color);
        if (warning) {
            MoneyColor.warning(a);
            a.setPadding(dp(6), dp(2), dp(6), dp(2));
        }
        col.addView(a, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        TextView d = new TextView(this);
        d.setText(getString(R.string.card_bar_due_on, date));
        d.setTextSize(11);
        d.setTextColor(getResources().getColor(R.color.muted));
        col.addView(d);
        if (detail != null) {
            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(CardDetailActivity.this);
                    b.setTitle(R.string.card_closed_title);
                    b.setMessage(detail);
                    b.setPositiveButton(android.R.string.ok, null);
                    b.show();
                }
            });
        }
        return col;
    }

    /** One end of the bar, rounded so the two halves read as one measure. */
    private View segment(int color) {
        View v = new View(this);
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(7));
        v.setBackground(d);
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void showInstallmentDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_installment, null);
        final EditText name = (EditText) view.findViewById(R.id.inst_name_input);
        final EditText total = (EditText) view.findViewById(R.id.inst_total_input);
        final EditText count = (EditText) view.findViewById(R.id.inst_count_input);
        final EditText day = (EditText) view.findViewById(R.id.inst_day_input);
        final TextView preview = (TextView) view.findViewById(R.id.inst_preview);
        name.setSelectAllOnFocus(true);
        total.setSelectAllOnFocus(true);
        count.setSelectAllOnFocus(true);
        day.setSelectAllOnFocus(true);

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                long totalCents = Fmt.parseCents(total.getText().toString());
                int n = parseCount(count.getText().toString());
                if (totalCents > 0 && n > 0) {
                    Installment tmp = new Installment();
                    tmp.totalCents = totalCents;
                    tmp.payments = n;
                    preview.setText(getString(R.string.installment_preview, Fmt.money(Cards.monthly(tmp))));
                } else {
                    preview.setText("");
                }
            }
        };
        total.addTextChangedListener(watcher);
        count.addTextChangedListener(watcher);

        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.add_installment)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nm = name.getText().toString().trim();
                        long totalCents = Fmt.parseCents(total.getText().toString());
                        int n = parseCount(count.getText().toString());
                        int dd = CardActivity.parseDay(day.getText().toString());
                        if (nm.length() == 0 || totalCents <= 0 || n <= 0 || dd == 0) {
                            toast(getString(R.string.bad_input));
                            return;
                        }
                        Installment in = new Installment();
                        in.cardId = card.id;
                        in.name = nm;
                        in.totalCents = totalCents;
                        in.payments = n;
                        in.firstDueAt = firstDue(dd);
                        db.insertInstallment(in);
                        InstallmentEngine.apply(CardDetailActivity.this);
                        toast(getString(R.string.installment_saved));
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    /** First payment on the given day of the month, moving to next month once it has passed. */
    private long firstDue(int dayOfMonth) {
        Calendar now = Calendar.getInstance();
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar first = (Calendar) start.clone();
        int maxDay = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        first.set(Calendar.DAY_OF_MONTH, Math.min(dayOfMonth, maxDay));
        if (first.before(start) && now.get(Calendar.DAY_OF_MONTH) != first.get(Calendar.DAY_OF_MONTH)) {
            first.add(Calendar.MONTH, 1);
        }
        first.set(Calendar.HOUR_OF_DAY, 9);
        return first.getTimeInMillis();
    }

    private void showPaymentDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_payment, null);
        final EditText amount = (EditText) view.findViewById(R.id.pay_amount_input);
        amount.setSelectAllOnFocus(true);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.pay_card)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        long cents = Fmt.parseCents(amount.getText().toString());
                        if (cents <= 0) {
                            toast(getString(R.string.bad_input));
                            return;
                        }
                        db.insertCardPayment(card.id, cents, System.currentTimeMillis());
                        toast(getString(R.string.payment_saved));
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    private void confirmDeleteInstallment(final Installment in) {
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.delete_installment_title)
                .setMessage(in.name)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteInstallment(in.id);
                        render();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static int parseCount(String raw) {
        try {
            int v = Integer.parseInt(raw.trim());
            return v > 0 && v <= 120 ? v : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private class InstallmentAdapter extends BaseAdapter {

        final List<Installment> items = new ArrayList<Installment>();

        void setItems(List<Installment> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Installment getItem(int i) {
            return items.get(i);
        }

        @Override
        public long getItemId(int i) {
            return items.get(i).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(CardDetailActivity.this).inflate(R.layout.row_installment, parent, false);
            }
            Installment in = items.get(position);
            Calendar today = Calendar.getInstance();
            int paid = Cards.paidCount(in, today);
            TextView name = (TextView) v.findViewById(R.id.inst_name);
            TextView sub = (TextView) v.findViewById(R.id.inst_sub);
            TextView amount = (TextView) v.findViewById(R.id.inst_amount);
            name.setText(in.name);
            String progress = Fmt.count(CardDetailActivity.this, R.string.installment_progress, Math.min(paid + 1, in.payments), in.payments);
            String next = paid >= in.payments ? "" : dayFmt.format(Cards.nextDue(in, today).getTime());
            sub.setText(next.length() == 0 ? progress : getString(R.string.installment_sub, progress, next));
            amount.setText(getString(R.string.installment_amount_line, Fmt.money(Cards.monthly(in))));
            MoneyColor.set(amount, R.color.ink_text);
            Fonts.markBold(amount);
            Fonts.apply(v);
            return v;
        }
    }
}
