package eg.alaa.masareefy;

import android.widget.TextView;

/** Colour encodes the role of a number, not its sign. */
final class MoneyColor {
    private MoneyColor() {}

    static int role(boolean movement, String direction) {
        return movement ? R.color.ink_text
                : "in".equals(direction) ? R.color.money_income : R.color.money_expense;
    }

    static int role(Expense e) {
        return role(e.isMovement() || (e.isNonIncomeCredit() && !"refund".equals(e.kind)), e.direction);
    }
    static int role(PendingExpense p) {
        return role(p.isAtm() || p.isOwnWalletCredit() || p.requiresPostingRule() || p.requiresCreditNature() || "transfer".equals(p.kind) || "card_payment".equals(p.kind), p.direction);
    }
    static void set(TextView view, int color) {
        view.setTextColor(view.getContext().getColor(color));
    }
    static void warning(TextView view) {
        set(view, R.color.warning_text);
        view.setBackgroundResource(R.drawable.bg_money_warning);
    }
}
