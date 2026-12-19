package eg.alaa.masareefy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The message states the balance after the movement. The account says what it held before. If
 * before ± amount does not equal after, one of the three figures is wrong and the row has to say
 * so instead of entering it quietly.
 */
public class SmsBalanceMatchTest {

    private static Account account(long balanceCents) {
        Account a = new Account();
        a.id = 1;
        a.name = "بنك مصر";
        a.mask = "9025";
        a.kind = "debit";
        a.balanceCents = balanceCents;
        return a;
    }

    private static PendingExpense movement(String direction, long amountCents, long afterCents) {
        PendingExpense p = new PendingExpense();
        p.amountCents = amountCents;
        p.direction = direction;
        p.balanceCents = afterCents;
        p.kind = "cib_debit_purchase";
        return p;
    }

    @Test
    public void outgoingThatReconcilesIsClean() {
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 976000L), account(1000000L)));
    }

    @Test
    public void incomingThatReconcilesIsClean() {
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("in", 1200000L, 2200000L), account(1000000L)));
    }

    @Test
    public void outgoingThatDoesNotReconcileIsFlagged() {
        assertTrue(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 970000L), account(1000000L)));
    }

    @Test
    public void incomingThatDoesNotReconcileIsFlagged() {
        assertTrue(SmsIngest.balanceDoesNotAddUp(movement("in", 1200000L, 2100000L), account(1000000L)));
    }

    /** Nothing to compare against is not a mismatch: an unknown balance is unknown, not wrong. */
    @Test
    public void noKnownBalanceIsNotAMismatch() {
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 976000L), account(0L)));
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 0L), account(1000000L)));
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 976000L), null));
    }

    /** A credit card states an available limit, which moves the opposite way. Not judged here. */
    @Test
    public void creditCardsAreNotJudgedByARunningBalance() {
        Account card = account(1000000L);
        card.kind = "credit";
        card.limitCents = 1500000L;
        assertFalse(SmsIngest.balanceDoesNotAddUp(movement("out", 24000L, 976000L), card));
    }
}
