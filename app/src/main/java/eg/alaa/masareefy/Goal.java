package eg.alaa.masareefy;

/** A savings goal: what he is saving for, how much, and how far he has got. */
public class Goal {
    public long id;
    public String name = "";
    public long targetCents;
    public long savedCents;
    /** 0 when he did not set a date. */
    public long targetDate;
    public boolean roundUp;
    public String icon = "";
    public int color;
    /** Automatic contribution: amount, cadence (كل/أسبوع/شهر) and the account it leaves. */
    public long autoCents;
    public String autoCycle = "";
    public long accountId;
}
