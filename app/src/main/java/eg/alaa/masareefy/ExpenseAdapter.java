package eg.alaa.masareefy;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ExpenseAdapter extends ArrayAdapter<Expense> {

    private Runnable afterName;
    private Map<String, Cat> cats = new HashMap<String, Cat>();
    // Arabic-Indic digits like the amounts beside them: the screen should not mix styles.
    private final SimpleDateFormat time = new SimpleDateFormat("h:mm a", new Locale("ar", "EG"));

    public ExpenseAdapter(Context ctx) {
        super(ctx, R.layout.row_expense);
    }

    void onRecipientNamed(Runnable callback) { afterName = callback; }

    private void askRecipient(Expense e) {
        Context context = getContext();
        android.widget.EditText input = Ui.input(context, "اسم المستلم");
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        android.app.AlertDialog dialog = new Dialogs.ThemedBuilder(context).setTitle("ضيف اسم")
                .setView(input).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null).create();
        dialog.setOnShowListener(d -> dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { input.setError("اكتب اسم المستلم"); return; }
                    try (ExpenseDb db = new ExpenseDb(context)) {
                        if (!db.nameInstantRecipient(e.id, name)) {
                            Ui.toast(context, "الحركة اتغيّرت. افتحها تاني.");
                        } else e.note = name;
                    }
                    dialog.dismiss();
                    if (afterName != null) afterName.run();
                    else notifyDataSetChanged();
                }));
        dialog.show();
    }

    private static boolean sameDay(long a, long b) {
        Calendar ca = Calendar.getInstance();
        ca.setTimeInMillis(a);
        Calendar cb = Calendar.getInstance();
        cb.setTimeInMillis(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
                && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
    }

    /** "اليوم — الثلاثاء 8", "أمس — الاثنين 7", or "الأحد 30" for older days. */
    private String headerFor(long at) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        Calendar today = Calendar.getInstance();
        String rel = "";
        if (sameDay(at, today.getTimeInMillis())) {
            rel = getContext().getString(R.string.day_today);
        } else {
            Calendar y = Calendar.getInstance();
            y.add(Calendar.DAY_OF_MONTH, -1);
            if (sameDay(at, y.getTimeInMillis())) {
                rel = getContext().getString(R.string.day_yesterday);
            }
        }
        Calendar atDay = Calendar.getInstance();
        atDay.setTimeInMillis(at);
        Calendar now = Calendar.getInstance();
        boolean otherMonth = atDay.get(Calendar.YEAR) != now.get(Calendar.YEAR)
                || atDay.get(Calendar.MONTH) != now.get(Calendar.MONTH);
        // «السبت ٥» alone is ambiguous once the list reaches back past this month.
        String pattern = otherMonth ? "EEEE d MMMM" : "EEEE d";
        String dow = Fmt.digits(new SimpleDateFormat(pattern, new Locale("ar", "EG"))
                .format(new Date(at)));
        return rel.length() == 0 ? dow : rel + " — " + dow;
    }

    public void setCats(Map<String, Cat> map) {
        this.cats = map == null ? new HashMap<String, Cat>() : map;
        notifyDataSetChanged();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView;
        if (v == null) {
            v = LayoutInflater.from(getContext()).inflate(R.layout.row_expense, parent, false);
        }
        Expense e = getItem(position);
        TextView dayLabel = (TextView) v.findViewById(R.id.row_day);
        Expense prev = position > 0 ? getItem(position - 1) : null;
        if (e != null && (prev == null || !sameDay(prev.createdAt, e.createdAt))) {
            dayLabel.setVisibility(View.VISIBLE);
            dayLabel.setText(headerFor(e.createdAt));
        } else {
            dayLabel.setVisibility(View.GONE);
        }
        TextView icon = (TextView) v.findViewById(R.id.row_icon);
        TextView title = (TextView) v.findViewById(R.id.row_title);
        TextView sub = (TextView) v.findViewById(R.id.row_sub);
        TextView amount = (TextView) v.findViewById(R.id.row_amount);

        TextView recipient = v.findViewById(R.id.row_add_recipient);
        boolean unnamed = e != null && "instant_transfer_debit".equals(e.kind)
                && "out".equals(e.direction) && (e.note == null || e.note.trim().isEmpty());
        recipient.setVisibility(unnamed ? View.VISIBLE : View.GONE);
        recipient.setOnClickListener(unnamed ? view -> askRecipient(e) : null);
        if (e != null) {
            String cat = e.category == null || e.category.length() == 0 ? "؟" : e.category;
            if ("card_payment".equals(e.kind)) {
                cat = getContext().getString(R.string.kind_card_payment);
            } else if (e.internal) {
                cat = getContext().getString(R.string.transfer_between_accounts);
            }
            icon.setText(cat.substring(0, 1));
            title.setText(e.parts.isEmpty() ? cat : "فاتورة مقسّمة");
            StringBuilder sb = new StringBuilder();
            if (e.note != null && e.note.length() > 0) {
                sb.append(e.note).append(" • ");
            }
            if (!e.parts.isEmpty()) {
                for (java.util.Map.Entry<String, Long> part : e.parts.entrySet()) {
                    sb.append(part.getKey()).append(" ").append(Fmt.money(part.getValue())).append(" · ");
                }
            }
            sb.append(e.method);
            sb.append(" • ");
            sb.append(time.format(new Date(e.createdAt)));
            if ("sms".equals(e.source)) {
                sb.append(" • ").append(getContext().getString(R.string.sms_source));
            }
            sub.setText(sb.toString());
            boolean income = "in".equals(e.direction) && !e.isMovement() && !e.isNonIncomeCredit();
            String sign = "refund".equals(e.kind) || income ? "+" : e.isMovement() || e.isNonIncomeCredit() ? "" : "−";
            amount.setText(sign + Fmt.money(e.amountCents) + " "
                    + getContext().getString(R.string.egp));
            MoneyColor.set(amount, MoneyColor.role(e));
            icon.setTypeface(Fonts.regular());
            title.setTypeface(Fonts.regular());
            sub.setTypeface(Fonts.regular());
            Fonts.markBold(amount);
        }
        return v;
    }
}
