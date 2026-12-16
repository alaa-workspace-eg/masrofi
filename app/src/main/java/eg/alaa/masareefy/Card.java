package eg.alaa.masareefy;

public class Card {
    public long id;
    public String name = "";
    public long limitCents;
    /** The credit account this card is, or 0 when it has not been linked. */
    public long accountId;
    /** The day of the month the statement period opens. */
    public int startDay = 1;
    /** The day of the month the statement closes, in the month after it opened. */
    public int closingDay = 1;
    public int dueDay = 1;
    public boolean active = true;
}
