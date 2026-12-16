package eg.alaa.masareefy;

/** One reconciliation: the bank's post-transaction balance against the app's figure at that moment. */
public class BalanceCheck {
    public long id;
    public long accountId;
    public String mask = "";
    public long smsCents;
    public long appCents;
    public long gapCents;
    public long checkedAt;
    public boolean resolved;
}
