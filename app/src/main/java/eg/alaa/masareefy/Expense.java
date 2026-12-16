package eg.alaa.masareefy;

public class Expense {
    public long id;
    public long amountCents;
    public String category = "";
    public String method = "";
    public String note = "";
    public long createdAt;
    public String source = "manual";
    public String direction = "out";
    /** A move of money, not spending: never counted in income or expense totals. */
    public boolean isTransfer;
    /** "transfer" between his accounts, or "card_payment" to a credit card. */
    public String kind = "";
    /** The other side of an internal transfer, or 0 while it stands alone. */
    public long pairId;
    /** Both sides of a confirmed internal transfer. */
    public boolean internal;
    /** Which of his accounts the money left or reached, as the bank masks it. */
    public String accountMask = "";
    public long accountId;
    /** must / need / want, or empty. A tag on the spending, never a budget. */
    public String tag = "";
    public final java.util.Map<String, Long> parts = new java.util.LinkedHashMap<>();

    java.util.Map<String, Long> allocations() {
        return parts.isEmpty() ? java.util.Collections.singletonMap(category, amountCents) : parts;
    }

    String categoryLabel() {
        return parts.isEmpty() ? category : android.text.TextUtils.join(" + ", parts.keySet());
    }

    /** Refunds and borrowing are credits, not earnings. */
    public boolean isNonIncomeCredit() {
        return "in".equals(direction) && ("refund".equals(kind) || "loan_proceeds".equals(kind));
    }

    /** Moves between accounts and card settlements are not income or spending. */
    public boolean isMovement() {
        return internal || isTransfer || "transfer".equals(kind) || "card_payment".equals(kind);
    }
}
