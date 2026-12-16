package eg.alaa.masareefy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wallet messages that are not Vodafone's: e& (etisalat money) writes a shorter receipt with no
 * operation clock. Only the shapes that actually moved money are read here; a wallet balance on its
 * own is not a transaction and stays in the queue for him to look at.
 */
final class WalletSms {

    private static final String MONEY = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String PHONE = "((?:\\+20|0020|0)?1[0-9]{9})";

    /** «تم شحن ٤٥.٠٠ج.م لرقم ٠١٠... من محفظة اتصالات كاش»: airtime bought with wallet money. */
    private static final Pattern RECHARGE = Pattern.compile(
            "تم شحن\\s*" + MONEY + "\\s*ج\\.?م\\s*لرقم(?:ك)?\\s*" + PHONE
                    + "\\s*من محفظة[^\\n]*");

    /** The remaining wallet balance, when the same message carries it. */
    private static final Pattern BALANCE = Pattern.compile(
            "رصيد محفظتك الحالي\\s*" + MONEY + "\\s*ج\\.?م");

    /** «تم إيداع مبلغ ١٠٠.٠٠ في حسابك بنجاح من رقم حساب ... المسجل باسم ...». */
    private static final Pattern DEPOSIT = Pattern.compile(
            "تم إيداع مبلغ\\s*" + MONEY + "\\s*في حسابك\\s*بنجاح\\s*من رقم حساب\\s*([0-9*]+)"
                    + "\\s*المسجل ب[اإ]سم\\s*([^\\n.]*)");

    private WalletSms() {
    }

    static SmsParser.Result parse(String text) {
        Matcher deposit = DEPOSIT.matcher(text);
        if (deposit.find()) {
            long cents = Fmt.parseCents(deposit.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = new SmsParser.Result();
            r.amountCents = cents;
            r.direction = "in";
            r.kind = "wallet_deposit";
            r.payee = deposit.group(3).trim();
            r.merchant = r.payee;
            r.counterpartyPhone = deposit.group(2);
            r.method = "محفظة";
            r.category = "";
            r.needsCategory = true;
            return r;
        }
        Matcher recharge = RECHARGE.matcher(text);
        if (recharge.find()) {
            long cents = Fmt.parseCents(recharge.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = new SmsParser.Result();
            r.amountCents = cents;
            r.direction = "out";
            r.kind = "wallet_recharge";
            r.counterpartyPhone = recharge.group(2);
            r.merchant = "شحن موبايل";
            r.method = "محفظة";
            r.category = "فواتير";
            r.subcategory = "موبايل وإنترنت";
            Matcher balance = BALANCE.matcher(text);
            if (balance.find()) {
                r.balanceCents = Fmt.parseCents(balance.group(1));
            }
            return r;
        }
        return null;
    }
}
