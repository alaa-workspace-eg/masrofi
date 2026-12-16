package eg.alaa.masareefy;

/**
 * Reconciliation, never correction: the parsed transaction is applied first, then the bank's
 * post-transaction balance is compared with the app's figure and the difference is recorded for
 * him to look at. Nothing is adjusted automatically.
 */
public final class Reconcile {

    private Reconcile() {
    }

    /** Applies the transaction to its account, then records the check. Null when there is nothing to compare. */
    public static BalanceCheck apply(ExpenseDb db, PendingExpense p) {
        if (p == null || ((p.account == null || p.account.isEmpty()) && !p.kind.startsWith("vodafone_wallet_"))) {
            return null;
        }
        Account a = db.smsAccount(p);
        if (a == null) return null;
        boolean transferFee = p.feeCents > 0 && ("transfer".equals(p.kind) || "instant_transfer_debit".equals(p.kind) || "vodafone_wallet_debit".equals(p.kind)) && "out".equals(p.direction);
        if (transferFee) db.moveBalance(a.id, -p.feeCents);
        // A credit card reports an available limit, not a balance to compare here.
        if (a.isCredit()) return null;
        long delta = "in".equals(p.direction) ? p.amountCents : -p.amountCents;
        if (p.hasAccountBalance() || transferFee || p.kind.startsWith("instant_transfer_"))
            db.moveBalance(a.id, delta);
        if (!p.hasAccountBalance()) return null;
        Account after = db.account(a.id);
        long app = after == null ? 0 : after.balanceCents;
        long id = db.insertBalanceCheck(a.id, a.mask, p.balanceCents, app);
        BalanceCheck b = new BalanceCheck();
        b.id = id;
        b.accountId = a.id;
        b.mask = a.mask;
        b.smsCents = p.balanceCents;
        b.appCents = app;
        b.gapCents = app - p.balanceCents;
        b.checkedAt = System.currentTimeMillis();
        return b;
    }

    /**
     * A credit-card message carries no balance, only an available limit, so it is stored on the
     * account and never compared with anything.
     */
    public static void applyLimit(ExpenseDb db, PendingExpense p) {
        if (p == null || !"credit".equals(p.cardType) || p.account == null || p.account.length() == 0) {
            return;
        }
        Account a = db.smsAccount(p);
        if (a != null && a.isCredit() && (p.availableLimitCents > 0
                || ("card".equals(p.kind) && p.patternLabel.startsWith("CIB")))) {
            db.recordCardAvailable(a.id, p.availableLimitCents,
                    p.happenedAt > 0 ? p.happenedAt : p.receivedAt);
        }
    }

    /** The first message that claims a mask also says whether it is a debit or a credit card. */
    public static void learnCardType(ExpenseDb db, PendingExpense p) {
        if (p == null || p.cardType == null || p.cardType.length() == 0
                || p.account == null || p.account.length() == 0) {
            return;
        }
        Account a = db.smsAccount(p);
        if (a != null && !p.cardType.equals(a.kind)) {
            db.setAccountKind(a.id, p.cardType);
        }
    }

    /** True when the two figures agree to the piastre, in which case the app says nothing. */
    public static boolean matches(BalanceCheck b) {
        return b == null || Math.abs(b.gapCents) < 1;
    }
}
