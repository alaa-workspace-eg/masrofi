package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Two rules taken from a parser built on real Egyptian bank messages: the Arabic thousands
 * separator is a separator, and a masked account is decided by the digits after its last mask.
 */
public class SmsAmountAndMaskTest {

    /**
     * Before this rule the amount came back as -1, the parser dropped the message, and a real
     * movement of 2,500.10 never appeared at all.
     */
    @Test
    public void arabicThousandsSeparatorParsesAsMoney() {
        assertEquals(250010L, Fmt.parseCents("٢٬٥٠٠٫١٠"));
        assertEquals(250010L, Fmt.parseCents("2٬500٫10"));
        assertEquals(120000L, Fmt.parseCents("١٬٢٠٠٫٠٠"));
    }

    /** The Latin forms keep working: this is an addition, not a replacement. */
    @Test
    public void latinSeparatorsStillParse() {
        assertEquals(250010L, Fmt.parseCents("2,500.10"));
        assertEquals(250010L, Fmt.parseCents("2500.10"));
    }

    /** Two digits after the last mask are not four: the account is unknown, not guessed. */
    @Test
    public void twoDigitsAfterTheMaskAreNotAnAccount() {
        assertEquals("", SmsParser.last4("101XX58XXX01"));
    }

    /** The digits that matter are the ones after the mask, not the first run in the value. */
    @Test
    public void theMaskDecidesWhichDigitsCount() {
        assertEquals("3091", SmsParser.last4("1234XXXXXXX3091"));
        assertEquals("6621", SmsParser.last4("********6621"));
    }

    /** Three digits after a mask mean the first of the four is masked too. */
    @Test
    public void threeDigitsAfterAMaskKeepTheMaskedOne() {
        assertEquals("X675", SmsParser.last4("XXX675"));
    }

    /** A value with no mask still reduces to its own last four. */
    @Test
    public void unmaskedValuesKeepTheirLastFour() {
        assertEquals("9025", SmsParser.last4("733*9025"));
        assertEquals("5071", SmsParser.last4("5071"));
    }
}
