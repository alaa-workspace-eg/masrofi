package eg.alaa.masareefy;

import android.app.Activity;
import android.widget.LinearLayout;

final class OwnWalletCreditReview {
    private OwnWalletCreditReview() {}

    static LinearLayout row(Activity host, ExpenseDb db, PendingExpense p, Runnable refresh) {
        LinearLayout card = Ui.card(host);
        Ui.add(card, Ui.strong(host, "تحويل بين حساباتك"), 0);
        Ui.add(card, Ui.muted(host, "رقم المرسل هو نفس رقم محفظتك في الرسالة. الحركة مش دخل ولا مصروف."), 3);
        Ui.add(card, Ui.strong(host, Fmt.money(p.amountCents) + " ج.م"), 4);
        Ui.add(card, Ui.primary(host, "أكد التحويل", v -> save(host, db, p, null, refresh)), 8);
        Ui.add(card, Ui.ghost(host, "غيّر نوع الحركة", v ->
                CreditNature.choose(host, nature -> save(host, db, p, nature, refresh))), 5);
        Ui.add(card, Ui.ghost(host, "تجاهل الرسالة", v -> { db.deletePending(p.id); refresh.run(); }), 5);
        return card;
    }

    private static void save(Activity host, ExpenseDb db, PendingExpense p, CreditNature nature, Runnable refresh) {
        if (PendingCard.record(host, db, p, nature) != null) refresh.run();
        else Ui.toast(host, "راجع ربط المحفظة الأول.");
    }
}
