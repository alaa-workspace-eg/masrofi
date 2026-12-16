package eg.alaa.masareefy;

/** Recurring income: a salary, freelance work, a payout. Feeds the expected cash flow. */
public class Income {
    public long id;
    public String name = "";
    public String type = "";
    public long amountCents;
    public String cycle = Plans.MONTHLY;
    public long startAt;
    public int chargeDay = 1;
    public String category = "";
    public String account = "";
    public boolean remindOn = true;
    public int remindDays = 1;
    public String note = "";
    public boolean active = true;

    public long monthly() {
        return Plans.monthlyEquivalent(cycle, amountCents);
    }
}
