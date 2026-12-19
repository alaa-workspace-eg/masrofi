package eg.alaa.masareefy;

public class PendingExpense {
    public long id;
    public long amountCents;
    public long feeCents;
    public long installmentMonthly, installmentDue;
    public int installmentCount;
    boolean isConversion() { return "cib_installment_conversion".equals(kind); }
    public String merchant = "";
    public String sender = "";
    public String cardLast4 = "";
    public String method = "";
    public String category = "";
    public String rawBody = "";
    public String sourceHash = "";
    public long receivedAt;
    public String patternLabel = "";
    public String payee = "";
    public String counterpartyPhone = "";
    public String reference = "";
    public String account = "";
    public long balanceCents;
    /**
     * The message states the balance before and after, and the two do not reconcile with the
     * amount. The row still reaches the queue, but it says so instead of entering a figure he has
     * no reason to trust.
     */
    public boolean balanceMismatch;
    boolean hasAccountBalance() { return balanceCents > 0 || "cib_debit_purchase".equals(kind) || "cib_atm_withdrawal".equals(kind) || kind.startsWith("vodafone_wallet_"); }
    public long happenedAt;
    public String kind = "";
    /** ATM is recognized but does not post until its ledger rule has been decided. */
    public boolean requiresPostingRule() { return isSettlementLeg() || isConversion() || isWalletBalance(); }
    boolean isWalletBalance() { return "vodafone_wallet_balance".equals(kind); }
    boolean isAtm() { return "atm_withdrawal".equals(kind) || "cib_atm_withdrawal".equals(kind); }
    public boolean isSettlementLeg() {
        return "cib_settlement_debit".equals(kind) || "cib_settlement_credit".equals(kind);
    }
    String postingHoldLabel() {
        if (isWalletBalance()) return "تحديث رصيد المحفظة";
        if (isConversion()) return "تقسيط مستني تأكيد الشراء الأصلي";
        if (isSettlementLeg()) return "حركة سداد مستنية المطابقة";
        return "السحب لسه محتاج تحدد طريقة تسجيله.";
    }
    /** Salary from a recognized salary rule is known. Other credits still require a choice. */
    boolean isOwnWalletCredit() {
        return "vodafone_wallet_credit".equals(kind) && !account.isEmpty() && account.equals(counterpartyPhone);
    }
    public boolean requiresCreditNature() {
        return "in".equals(direction) && !isOwnWalletCredit() && !"salary".equals(kind) && !"transfer".equals(kind)
                && !"card_payment".equals(kind) && !"refund".equals(kind);
    }
    public String direction = "out";
    public boolean hasTime;
    public String wallet = "";
    public long availableLimitCents;
    public String subcategory = "";
    public boolean needsCategory;
    /** "debit" or "credit": which of the bank's two entities this message is about. */
    public String cardType = "";
}
