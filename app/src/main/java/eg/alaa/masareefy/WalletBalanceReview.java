package eg.alaa.masareefy;

import android.app.Activity;
import android.widget.LinearLayout;

final class WalletBalanceReview {
    private WalletBalanceReview() {}

    static LinearLayout row(Activity host, ExpenseDb db, PendingExpense p, Runnable refresh) {
        LinearLayout card = Ui.card(host);
        Ui.add(card, Ui.strong(host, "رصيد فودافون كاش"), 0);
        Ui.add(card, Ui.muted(host, "الرصيد في الرسالة: " + Fmt.money(p.balanceCents) + " ج.م"), 3);
        Ui.add(card, Ui.muted(host, "للمطابقة فقط، مش مصروف ولا دخل."), 3);
        Ui.add(card, Ui.primary(host, "طابق الرصيد", v -> {
            if (db.confirmWalletBalance(p)) refresh.run();
            else Ui.toast(host, "راجع ربط المحفظة الأول.");
        }), 6);
        Ui.add(card, Ui.ghost(host, "تجاهل الرسالة", v -> { db.deletePending(p.id); refresh.run(); }), 4);
        return card;
    }
}
