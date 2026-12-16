package eg.alaa.masareefy;

/** One recurring subscription the user pays for. */
public class Subscription {
    public long id;
    public String name = "";
    public String abbr = "";
    public String category = "";
    public long amountCents;
    public String cycle = "monthly";
    public long renewalAt;
    public int chargeDay = 1;
    public String account = "";
    public boolean remindOn = true;
    public int remindDays = 3;
    public boolean autoRecord = true;
    public String note = "";
    public int active = 1;
}
