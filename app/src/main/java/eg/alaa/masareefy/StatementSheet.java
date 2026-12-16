package eg.alaa.masareefy;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Read-only statement review using the same cards, spacing and type as Accounts. */
final class StatementSheet {
    private static final int MATCH = -1, WRAP = -2;
    private static final Locale AR = new Locale("ar", "EG");
    private static final class Row {
        String header, label, date;
        long signed;
        StatementCsv.Line bank;
        List<Expense> app = Collections.emptyList();
        Row(String header) { this.header = header; }
        Row(String label, String date, long signed, StatementCsv.Line bank, List<Expense> app) {
            this.header = null; this.label = label; this.date = date; this.signed = signed;
            this.bank = bank; this.app = app;
        }
    }

    static void show(Activity activity, Account account, StatementCsv.Comparison result) {
        final Dialog sheet = dialog(activity);
        LinearLayout bg = root(activity);
        Ui.add(bg, Ui.title(activity, "نتيجة مطابقة الكشف"), 0);
        Ui.add(bg, Ui.muted(activity, account.name + " · " + day(result.first) + " لحد " + day(result.last)), 3);
        LinearLayout totals = Ui.strip(activity);
        totals.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        total(activity, totals, "اتطابق", result.matched);
        total(activity, totals, "في الكشف بس", result.notInApp.size());
        total(activity, totals, "في التطبيق بس", result.notInStatement.size());
        Ui.add(bg, totals, 10);
        Ui.add(bg, Ui.muted(activity, "المطابقة حسب التاريخ والمبلغ والاتجاه. دوس على أي سطر للتفاصيل."), 7);
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("في الكشف بس"));
        for (StatementCsv.Line l : result.notInApp) rows.add(bankRow(l, Collections.emptyList()));
        if (result.notInApp.isEmpty()) rows.add(new Row("مفيش حركات ناقصة في التطبيق"));
        rows.add(new Row("في التطبيق بس"));
        for (Expense e : result.notInStatement) rows.add(new Row(label(e), appDate(e), signed(e), null, Collections.singletonList(e)));
        if (result.notInStatement.isEmpty()) rows.add(new Row("مفيش حركات ناقصة في الكشف"));
        if (!result.ambiguous.isEmpty()) {
            rows.add(new Row("محتاج مراجعة · " + Fmt.digits(Integer.toString(result.ambiguous.size()))));
            for (StatementCsv.Line l : result.ambiguous) rows.add(bankRow(l, result.candidates.get(l)));
        }
        if (!result.matchedLines.isEmpty()) {
            rows.add(new Row("الحركات المتطابقة"));
            for (StatementCsv.Line l : result.matchedLines) rows.add(bankRow(l, result.candidates.get(l)));
        }
        ListView list = new ListView(activity);
        list.setDivider(null);
        list.setScrollbarFadingEnabled(true);
        list.setAdapter(new android.widget.BaseAdapter() {
            public int getCount() { return rows.size(); }
            public Object getItem(int i) { return rows.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View recycled, android.view.ViewGroup parent) {
                Row r = rows.get(i);
                if (r.header != null) {
                    TextView title = Ui.strong(activity, r.header);
                    title.setPadding(0, Ui.dp(activity, 12), 0, Ui.dp(activity, 5));
                    Fonts.apply(title);
                    return title;
                }
                LinearLayout wrap = new LinearLayout(activity);
                wrap.setOrientation(LinearLayout.VERTICAL);
                wrap.setPadding(0, 0, 0, Ui.dp(activity, 5));
                LinearLayout card = Ui.card(activity);
                LinearLayout line = Ui.strip(activity);
                TextView name = Ui.strong(activity, r.label);
                name.setGravity(Gravity.START);
                name.setTextDirection(View.TEXT_DIRECTION_RTL);
                name.setMaxLines(2);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                line.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
                TextView amount = Ui.strong(activity, money(r.signed));
                MoneyColor.set(amount, r.app.size() == 1 ? MoneyColor.role(r.app.get(0))
                        : R.color.ink_text);
                amount.setPadding(Ui.dp(activity, 6), 0, Ui.dp(activity, 10), 0);
                line.addView(amount);
                card.addView(line);
                card.addView(Ui.muted(activity, r.date + (r.signed < 0 ? " · خصم" : " · إضافة")));
                wrap.addView(card);
                Fonts.apply(wrap);
                return wrap;
            }
        });
        list.setOnItemClickListener((parent, view, i, id) -> {
            Row r = rows.get(i);
            if (r.header == null) detail(activity, r);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, 0, 1);
        lp.topMargin = Ui.dp(activity, 6);
        bg.addView(list, lp);
        Ui.add(bg, Ui.primary(activity, "رجوع للحسابات", v -> sheet.dismiss()), 7);
        sheet.setContentView(bg);
        Fonts.apply(bg);
        sheet.show();
        sheet.getWindow().setLayout(MATCH, MATCH);
    }

    private static void detail(Activity activity, Row row) {
        Dialog d = dialog(activity);
        LinearLayout content = root(activity);
        Ui.add(content, Ui.title(activity, "تفاصيل الحركة"), 0);
        android.widget.ScrollView sc = new android.widget.ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        sc.addView(body);
        content.addView(sc, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout bank = Ui.card(activity);
        bank.addView(Ui.strong(activity, "في كشف البنك"));
        if (row.bank != null) {
            Ui.add(bank, Ui.muted(activity, day(row.bank.day)), 4);
            TextView bankAmount = Ui.strong(activity, money(row.bank.signedCents));
            // A CSV debit or credit alone cannot distinguish spending from a transfer.
            if (row.app.size() == 1) MoneyColor.set(bankAmount, MoneyColor.role(row.app.get(0)));
            bankAmount.setGravity(Gravity.START);
            Ui.add(bank, bankAmount, 4);
            Ui.add(bank, Ui.line(activity, clean(row.bank.description, "من غير وصف في الكشف"), 14,
                    activity.getResources().getColor(R.color.ink_text)), 5);
        } else Ui.add(bank, Ui.muted(activity, "مفيش سطر مطابق في الملف"), 5);
        Ui.add(body, bank, 10);
        LinearLayout app = Ui.card(activity);
        app.addView(Ui.strong(activity, "اللي متسجل في التطبيق"));
        if (row.app.isEmpty()) Ui.add(app, Ui.muted(activity, "مفيش حركة مطابقة"), 5);
        for (Expense e : row.app) {
            Ui.add(app, Ui.strong(activity, label(e)), 8);
            Ui.add(app, Ui.muted(activity, appDate(e) + " · " + e.categoryLabel()), 3);
            TextView appAmount = Ui.strong(activity, money(signed(e)));
            MoneyColor.set(appAmount, MoneyColor.role(e));
            appAmount.setGravity(Gravity.START);
            Ui.add(app, appAmount, 4);
        }
        Ui.add(body, app, 10);
        Ui.add(content, Ui.primary(activity, "رجوع للنتيجة", v -> d.dismiss()), 8);
        d.setContentView(content);
        Fonts.apply(content);
        d.show();
        d.getWindow().setLayout(MATCH, MATCH);
    }

    private static Row bankRow(StatementCsv.Line l, List<Expense> app) {
        return new Row(clean(l.description, "حركة في الكشف"), day(l.day), l.signedCents, l, app);
    }
    private static String label(Expense e) { return clean(e.note, clean(e.categoryLabel(), "حركة مسجّلة")); }
    private static String clean(String s, String fallback) {
        return s == null || s.trim().isEmpty() ? fallback : s.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]", " ").trim();
    }
    private static long signed(Expense e) { return "in".equals(e.direction) ? e.amountCents : -e.amountCents; }
    private static String money(long signed) { return "\u2066" + Fmt.money(signed) + "\u2069 ج.م"; }
    private static String appDate(Expense e) { return Fmt.digits(new SimpleDateFormat("d MMM yyyy", AR).format(e.createdAt)); }
    private static String day(String iso) {
        if (iso == null) return "";
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            return Fmt.digits(new SimpleDateFormat("d MMM yyyy", AR).format(fmt.parse(iso)));
        } catch (java.text.ParseException ex) { return Fmt.digits(iso); }
    }
    private static Dialog dialog(Activity a) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        return d;
    }
    private static LinearLayout root(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setBackgroundResource(R.color.ink_bg);
        int p = Ui.dp(a, 16);
        l.setPadding(p, p, p, p);
        return l;
    }
    private static void total(Activity a, LinearLayout row, String label, int count) {
        LinearLayout card = Ui.card(a);
        card.setGravity(Gravity.CENTER);
        card.setPadding(Ui.dp(a, 5), Ui.dp(a, 9), Ui.dp(a, 5), Ui.dp(a, 9));
        TextView number = Ui.strong(a, Fmt.digits(Integer.toString(count)));
        number.setGravity(Gravity.CENTER);
        TextView caption = Ui.muted(a, label);
        caption.setGravity(Gravity.CENTER);
        card.addView(number, new LinearLayout.LayoutParams(MATCH, WRAP));
        card.addView(caption, new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.setMargins(Ui.dp(a, 2), 0, Ui.dp(a, 2), 0);
        row.addView(card, p);
    }
}
