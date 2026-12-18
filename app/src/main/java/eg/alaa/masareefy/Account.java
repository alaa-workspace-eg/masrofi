package eg.alaa.masareefy;

/** One account he holds. The masked number comes from his bank SMS, never typed by hand. */
public class Account {
    public long id;
    public String name = "";
    /** Masked number as the bank writes it, e.g. 733*9025. Empty until an SMS matches. */
    public String mask = "";
    /** A debit card's tail is an alias for this account, not a separate account. */
    public String debitCardTail = "";
    public long balanceCents;
    /** "debit" has a balance, "credit" has an available limit. Two different reconciliations. */
    public String kind = "debit";
    /** Credit only: the available limit the bank last reported. Never money he has. */
    public long limitCents;
    /** Which bank or wallet this is, as a Providers slug. Empty for أخرى or a hand-typed account. */
    public String provider = "";
    /** Whether this account counts toward صافي الثروة. On unless he turns it off. */
    public boolean counted = true;
    /** When the row was written, so a build can tell what was already on the phone. */
    public long createdAt;

    public boolean isCredit() {
        return "credit".equals(kind);
    }

    /**
     * An asset is something he owns, like gold or a car. It has a value but it is not money he can
     * spend, so it never counts toward what he holds and it is never offered as a way to pay.
     */
    public boolean isAsset() {
        return "asset".equals(kind);
    }

    /**
     * A bank or wallet that reads below zero means the arithmetic and the bank disagree, not that he
     * has negative money. The app never shows a minus for one: it asks for a جرد instead.
     * Only a credit card may go negative, because that is debt he actually owes.
     */
    public boolean needsReconcile() {
        return !isCredit() && balanceCents < 0;
    }

    /** What this account contributes to a total: nothing while its numbers do not match. */
    public long countedCents() {
        return needsReconcile() ? 0L : balanceCents;
    }
}
