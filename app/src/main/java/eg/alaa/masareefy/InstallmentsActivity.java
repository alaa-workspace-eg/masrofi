package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Installments across every card, in the shape he asked for: what is due next, and what is left. */
public class InstallmentsActivity extends Activity {

    private ExpenseDb db;
    private InstallmentAdapter adapter;
    private LinearLayout figures;
    private EditText remainingInput;
    private TextView dueLine;
    private TextView empty;
    private final SimpleDateFormat dayFmt = Fmt.arDate("d MMM yyyy");

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_installments);
        Ui.navBar(this, "library");
        Fonts.load(this);
        db = new ExpenseDb(this);
        figures = (LinearLayout) findViewById(R.id.inst_figures);
        remainingInput = (EditText) findViewById(R.id.inst_remaining_input);
        dueLine = (TextView) findViewById(R.id.inst_due_line);
        empty = (TextView) findViewById(R.id.inst_empty);
        findViewById(R.id.inst_remaining_save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String raw = remainingInput.getText().toString().trim();
                long cents = Fmt.parseCents(raw);
                if (raw.length() == 0) {
                    db.setSetting("inst_remaining_manual", "");
                } else if (cents < 0) {
                    toast("اكتب رقم صحيح");
                    return;
                } else {
                    db.setSetting("inst_remaining_manual", String.valueOf(cents));
                }
                toast("اتحفظ");
                render();
            }
        });
        ListView list = (ListView) findViewById(R.id.inst_list);
        adapter = new InstallmentAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                Intent i = new Intent(InstallmentsActivity.this, InstallmentDetailActivity.class);
                i.putExtra(InstallmentDetailActivity.EXTRA_INSTALLMENT_ID, adapter.items.get(pos).id);
                startActivity(i);
            }
        });
        findViewById(R.id.btn_add_installment).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<Card> cards = db.cards();
                if (cards.isEmpty()) {
                    // A toast that only says "you need a card first" is a dead end: the card is
                    // the next thing he needs, so the button takes him to it.
                    toast(getString(R.string.need_card_first));
                    startActivity(new Intent(InstallmentsActivity.this, CardActivity.class));
                    return;
                }
                Intent i = new Intent(InstallmentsActivity.this, PlanFormActivity.class);
                i.putExtra(PlanFormActivity.EXTRA_MODE, PlanFormActivity.MODE_INST);
                i.putExtra(PlanFormActivity.EXTRA_CARD_ID, cards.get(0).id);
                startActivity(i);
            }
        });
        findViewById(R.id.btn_subs).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(InstallmentsActivity.this, SubscriptionsActivity.class));
            }
        });
        findViewById(R.id.btn_cards).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(InstallmentsActivity.this, CardActivity.class));
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.inst_title));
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
        List<Installment> items = db.allInstallments();
        adapter.setItems(items);
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);

        long monthlySum = 0;
        Calendar nearestDue = null;
        for (int i = 0; i < items.size(); i++) {
            Installment in = items.get(i);
            if (Cards.paidCount(in, today) >= in.payments) {
                continue;
            }
            monthlySum += Cards.monthly(in);
            Calendar due = Cards.nextDue(in, today);
            if (nearestDue == null || due.before(nearestDue)) {
                nearestDue = due;
            }
        }
        long paid = db.installmentPaidCents();
        long left = 0;
        for (int i = 0; i < items.size(); i++) {
            left += items.get(i).totalCents;
        }
        left = Math.max(0, left - paid);
        String manual = db.setting("inst_remaining_manual", "");
        // المتبقي is his own figure. Until he types it, the strip shows nothing: a number the app
        // worked out on its own would sit above an empty field and read as if it were his.
        String leftText = manual.length() > 0 ? Fmt.money(Long.parseLong(manual)) : "-";
        figures.removeAllViews();
        figures.addView(Ui.figures(this,
                new String[]{Fmt.money(monthlySum), Fmt.money(monthlySum * 12),
                        Fmt.money(paid), leftText},
                new String[]{"شهريًا", "في السنة", "المدفوع", "المتبقي"}));
        if (manual.length() == 0) {
            remainingInput.setText("");
        }
        // With nothing installed, the manual-remaining field and the "nothing due" line are two
        // controls with nothing behind them, so they stay out of the way until there is something
        // to be short of. The empty line under them already says what to do.
        View remainingRow = findViewById(R.id.inst_remaining_row);
        boolean any = adapter.activeCount() > 0;
        if (remainingRow != null) {
            remainingRow.setVisibility(any ? View.VISIBLE : View.GONE);
        }
        dueLine.setVisibility(any ? View.VISIBLE : View.GONE);
        if (any) {
            dueLine.setText(nearestDue == null
                    ? "مفيش قسط مستحق"
                    : "مستحق بعد " + daysUntil(nearestDue, today) + " يوم · "
                            + adapter.activeCount() + " قسط نشط");
        }
    }

    private void confirmRecord(final Installment in) {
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
                        recordPayment(in);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.show();
        Dialogs.style(dlg, false);
    }

    private void recordPayment(Installment in) {
        Card card = db.card(in.cardId);
        String category = in.category == null || in.category.isEmpty()
                ? getString(R.string.installment_category) : in.category;
        InstallmentEngine.payNext(db, in, card, category, getString(R.string.method_credit));
        toast(getString(R.string.payment_recorded));
        render();
    }

    private void showAddDialog() {
        final List<Card> cards = db.cards();
        if (cards.isEmpty()) {
            toast(getString(R.string.need_card_first));
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_installment, null);
        // The card is a row the app draws itself: a platform Spinner opens a blank white panel
        // over this dialog in this theme.
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < cards.size(); i++) {
            names.add(cards.get(i).name);
        }
        final int[] chosenCard = {0};
        final TextView cardRow = Ui.line(this, names.get(0), 14,
                getResources().getColor(R.color.ink_text));
        cardRow.setBackgroundResource(R.drawable.bg_input);
        cardRow.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        cardRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.choose(InstallmentsActivity.this, getString(R.string.installment_card_title), null,
                        names, chosenCard[0], new Ui.Picker() {
                            @Override
                            public void pick(int which) {
                                chosenCard[0] = which;
                                cardRow.setText(names.get(which));
                            }
                        });
            }
        });
        LinearLayout holder = (LinearLayout) view;
        holder.addView(cardRow, 0);

        final EditText name = (EditText) view.findViewById(R.id.inst_name_input);
        final EditText total = (EditText) view.findViewById(R.id.inst_total_input);
        final EditText count = (EditText) view.findViewById(R.id.inst_count_input);
        final EditText day = (EditText) view.findViewById(R.id.inst_day_input);
        final EditText remind = (EditText) view.findViewById(R.id.inst_remind_input);
        name.setSelectAllOnFocus(true);
        total.setSelectAllOnFocus(true);
        count.setSelectAllOnFocus(true);
        day.setSelectAllOnFocus(true);
        remind.setSelectAllOnFocus(true);
        remind.setText("3");
        final TextView preview = (TextView) view.findViewById(R.id.inst_preview);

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
                        in.cardId = cards.get(Math.max(0, chosenCard[0])).id;
                        in.name = nm;
                        in.totalCents = totalCents;
                        in.payments = n;
                        in.firstDueAt = firstDue(dd);
                        int rd = parseRemind(remind.getText().toString());
                        in.remindDays = rd;
                        db.insertInstallment(in);
                        InstallmentEngine.apply(InstallmentsActivity.this);
                        toast(getString(R.string.installment_saved));
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    private long firstDue(int dayOfMonth) {
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar first = (Calendar) start.clone();
        first.set(Calendar.DAY_OF_MONTH, Math.min(dayOfMonth, first.getActualMaximum(Calendar.DAY_OF_MONTH)));
        if (first.before(start)) {
            first.add(Calendar.MONTH, 1);
        }
        first.set(Calendar.HOUR_OF_DAY, 9);
        return first.getTimeInMillis();
    }

    static int daysUntil(Calendar due, Calendar today) {
        Calendar a = Calendar.getInstance();
        a.setTimeInMillis(today.getTimeInMillis());
        a.set(Calendar.HOUR_OF_DAY, 0);
        a.set(Calendar.MINUTE, 0);
        a.set(Calendar.SECOND, 0);
        a.set(Calendar.MILLISECOND, 0);
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(due.getTimeInMillis());
        b.set(Calendar.HOUR_OF_DAY, 0);
        b.set(Calendar.MINUTE, 0);
        b.set(Calendar.SECOND, 0);
        b.set(Calendar.MILLISECOND, 0);
        long diff = b.getTimeInMillis() - a.getTimeInMillis();
        return (int) Math.round(diff / 86400000.0);
    }

    private static int parseCount(String raw) {
        try {
            int v = Integer.parseInt(raw.trim());
            return v > 0 && v <= 120 ? v : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static int parseRemind(String raw) {
        try {
            int v = Integer.parseInt(raw.trim());
            return v >= 0 && v <= 30 ? v : 3;
        } catch (Exception e) {
            return 3;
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

        int activeCount() {
            Calendar today = Calendar.getInstance();
            int n = 0;
            for (int i = 0; i < items.size(); i++) {
                if (Cards.paidCount(items.get(i), today) < items.get(i).payments) {
                    n++;
                }
            }
            return n;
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
                v = LayoutInflater.from(InstallmentsActivity.this)
                        .inflate(R.layout.row_installment_card, parent, false);
            }
            Installment in = items.get(position);
            Calendar today = Calendar.getInstance();
            Card card = db.card(in.cardId);
            int paid = Cards.paidCount(in, today);
            long monthly = Cards.monthly(in);
            long paidAmount = monthly * paid;
            long left = Cards.remaining(in, today);

            String avatar = "؟";
            if (card != null && card.name.length() > 0) {
                // Same badge rule as everywhere else: a short Arabic first word stays whole
                // instead of being cut to two letters («في» out of «فيزا»).
                avatar = Catalogue.custom(card.name).abbr;
            }
            ((TextView) v.findViewById(R.id.ic_avatar)).setText(avatar);
            ((TextView) v.findViewById(R.id.ic_bank)).setText(
                    (card == null ? "" : card.name) + " · " + in.name);
            ((TextView) v.findViewById(R.id.ic_sub)).setText(
                    getString(R.string.installment_card_sub, Fmt.money(in.totalCents)));
            int percent = in.payments <= 0 ? 0 : Math.round(paid * 100f / in.payments);
            ((TextView) v.findViewById(R.id.ic_percent)).setText(
                    Fmt.count(InstallmentsActivity.this, R.string.percent_line, percent));

            TextView nextAmount = (TextView) v.findViewById(R.id.ic_next_amount);
            TextView nextDate = (TextView) v.findViewById(R.id.ic_next_date);
            TextView daysLeft = (TextView) v.findViewById(R.id.ic_days_left);
            if (paid >= in.payments) {
                nextAmount.setText(R.string.paid_label_short);
                MoneyColor.set(nextAmount, R.color.muted);
                nextDate.setText("");
                daysLeft.setVisibility(View.GONE);
            } else {
                Calendar due = Cards.nextDue(in, today);
                nextAmount.setText(getString(R.string.next_payment_line, Fmt.money(monthly)));
                MoneyColor.set(nextAmount, R.color.ink_text);
                nextDate.setText(dayFmt.format(due.getTime()));
                daysLeft.setVisibility(View.VISIBLE);
                daysLeft.setText(Fmt.count(InstallmentsActivity.this, R.string.days_left, daysUntil(due, today)));
            }

            ProgressBar progress = (ProgressBar) v.findViewById(R.id.ic_progress);
            progress.setMax(Math.max(1, in.payments));
            progress.setProgress(paid);
            TextView record = (TextView) v.findViewById(R.id.ic_record);
            record.setVisibility(paid >= in.payments ? View.GONE : View.VISIBLE);
            final Installment rowIn = in;
            record.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmRecord(rowIn);
                }
            });

            LinearLayout dots = (LinearLayout) v.findViewById(R.id.ic_dots);
            renderDots(dots, paid, in.payments);

            ((TextView) v.findViewById(R.id.ic_paid_count)).setText(
                    Fmt.count(InstallmentsActivity.this, R.string.paid_count_line, paid));
            ((TextView) v.findViewById(R.id.ic_paid_amount)).setText(
                    getString(R.string.installment_amount_line, Fmt.money(paidAmount)));
            ((TextView) v.findViewById(R.id.ic_left_count)).setText(
                    Fmt.count(InstallmentsActivity.this, R.string.left_count_line, Math.max(0, in.payments - paid)));
            ((TextView) v.findViewById(R.id.ic_left_amount)).setText(
                    getString(R.string.installment_amount_line, Fmt.money(left)));

            Fonts.markBold((TextView) v.findViewById(R.id.ic_bank));
            Fonts.markBold((TextView) v.findViewById(R.id.ic_percent));
            Fonts.markBold(nextAmount);
            Fonts.apply(v);
            return v;
        }
    }

    static void renderDots(LinearLayout holder, int paid, int total) {
        if (holder == null) {
            return;
        }
        holder.removeAllViews();
        int shown = Math.min(total, 24);
        int size = Math.round(9 * holder.getResources().getDisplayMetrics().density);
        int gap = Math.round(3 * holder.getResources().getDisplayMetrics().density);
        for (int i = 0; i < shown; i++) {
            View dot = new View(holder.getContext());
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(i < paid ? holder.getContext().getColor(R.color.accent) : 0xFF1B3A52);
            dot.setBackground(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(0, 0, gap, 0);
            dot.setLayoutParams(lp);
            holder.addView(dot);
        }
    }
}
