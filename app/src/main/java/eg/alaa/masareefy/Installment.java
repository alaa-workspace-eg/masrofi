package eg.alaa.masareefy;

public class Installment {
    public long id;
    /** An existing purchase already counted as spending; installments only track settlement. */
    public long originalExpenseId;
    public long statedMonthly;
    public long cardId;
    public String name = "";
    public long totalCents;
    public int payments = 1;
    public long firstDueAt;
    public int remindDays = 3;
    public String category = "";
    public boolean autoRecord = true;
    public String note = "";
    public boolean active = true;
    /** What he says is left on the plan. -1 means he has not entered it: it stays empty. */
    public long remainingCents = -1;
    /**
     * How many payments he has actually settled. Dates alone cannot say it: «سددت» pays the next
     * one early, and the count has to move at that moment, not on the due date.
     */
    public int paidThrough;
}
