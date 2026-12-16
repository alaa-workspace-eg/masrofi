package eg.alaa.masareefy;

import android.app.Activity;
import android.widget.LinearLayout;
import java.util.Locale;

final class InstallmentConversion {
    private InstallmentConversion() {}

    /** Rounding one instalment to a piastre can accumulate at most half a piastre per payment. */
    static long fee(PendingExpense item) {
        long difference = Math.subtractExact(Math.multiplyExact(item.installmentMonthly,
                (long) item.installmentCount), item.amountCents);
        return difference > (item.installmentCount + 1L) / 2L ? difference : 0L;
    }

    static boolean valid(PendingExpense item) {
        if (!item.isConversion() || item.installmentCount < 1 || item.installmentMonthly < 1
                || item.amountCents < 1 || item.installmentDue < 1) return false;
        try {
            long difference = Math.subtractExact(Math.multiplyExact(item.installmentMonthly,
                    (long) item.installmentCount), item.amountCents);
            return difference >= -((item.installmentCount + 1L) / 2L);
        } catch (ArithmeticException bad) { return false; }
    }

    static String normalized(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT).trim().replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    static LinearLayout row(Activity host, ExpenseDb db, PendingExpense p, Runnable refresh) {
        LinearLayout card = Ui.card(host);
        Ui.add(card, Ui.strong(host, "تقسيط · " + p.merchant), 0);
        Ui.add(card, Ui.muted(host, Fmt.money(p.amountCents) + " ج.م · "
                + Fmt.digits(Integer.toString(p.installmentCount)) + " قسط × "
                + Fmt.money(p.installmentMonthly) + " ج.م"), 3);
        if (p.installmentDue > 0) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d MMMM yyyy", new Locale("ar", "EG"));
            f.setTimeZone(java.util.TimeZone.getTimeZone("Africa/Cairo"));
            Ui.add(card, Ui.muted(host, "أول قسط: " + Fmt.digits(f.format(new java.util.Date(p.installmentDue)))), 3);
        }
        Expense purchase = valid(p) ? db.conversionPurchase(p) : null;
        if (purchase != null) {
            long fee = fee(p);
            if (fee > 0) Ui.add(card, Ui.muted(host, "تكلفة التقسيط الإضافية: " + Fmt.money(fee) + " ج.م"), 3);
            Ui.add(card, Ui.primary(host, "اربط التقسيط بالمصروف", v -> {
                if (db.confirmConversion(p, purchase.id)) refresh.run();
                else Ui.toast(host, "الشراء المطابق اتغيّر. راجع الحركات تاني.");
            }), 6);
        } else {
            Ui.add(card, Ui.muted(host, valid(p) ? "محتاج شراء واحد مطابق وكارت مربوط. مفيش مصروف هيتسجل تاني."
                    : "أرقام خطة التقسيط محتاجة مراجعة قبل التسجيل."), 4);
        }
        Ui.add(card, Ui.ghost(host, "تجاهل الرسالة", v -> { db.deletePending(p.id); refresh.run(); }), 4);
        return card;
    }
}
