package eg.alaa.masareefy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The receipt fields are labelled, and the operation clock is time followed by YY-MM-DD. */
final class VodafoneCashSms {
    private static final String MONEY = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String PHONE = "((?:\\+20|0020|0)1[0-9]{9})";
    private static final Pattern CREDIT = Pattern.compile("(?m)^\\s*تم استلام مبلغ\\s*" + MONEY
            + "\\s*جنيه\\s+من رقم\\s*" + PHONE + "\\s+المسجل ب[اإ]سم\\s+([^\\n]+?)"
            + "\\s+على رقم محفظتك\\s*" + PHONE + "\\s*[.]?\\h*$");
    private static final Pattern DEBIT = Pattern.compile("(?m)^\\h*تم تحويل\\h*" + MONEY
            + "\\h*جنيه\\h+لرقم\\h*" + PHONE + "\\h+مصاريف الخدمة\\h*" + MONEY
            + "\\h*جنيه\\h+رصيد حسابك ف[ىي] فودافون كاش الحالي\\h*" + MONEY + "\\h*[.]?\\h*$");
    private static final Pattern BALANCE = Pattern.compile("(?m)^\\h*رصيدك الحالي\\h*:\\h*" + MONEY + "\\h*جنيه\\h*[:;.]?\\h*$");
    private static final Pattern CLOCK = Pattern.compile("(?m)^\\h*تاريخ العملية\\h*:?\\h*([0-9]{1,2}:[0-9]{2})\\h+([0-9]{2})-([0-9]{2})-([0-9]{2})\\h*[:;.]?\\h*$");
    private static final Pattern REFERENCE = Pattern.compile("(?m)^\\h*رقم العملية\\h*:?\\h*([0-9]{4,40})\\h*[:;.]?\\h*$");

    private static final Pattern TOPUP = Pattern.compile("(?m)^\\h*تم شحن رصيد ب\\h*" + MONEY
            + "\\h*ج(?:نيه)?\\h+بنجاح إلى رقم\\h*" + PHONE + "\\h+وخصم\\h*" + MONEY
            + "\\h*ج(?:نيه)?\\h+من محفظتك شاملة الضريبة[;؛]\\h*رصيد حسابك ف[ىي] فودافون كاش الحالي\\h*"
            + MONEY + "\\h*[.]?\\h*$");
    private static final Pattern BALANCE_ONLY = Pattern.compile("^\\s*رصيد حسابك ف[ىي] فودافون كاش الحالي\\s*" + MONEY
            + "\\s*جنيه[؛;]\\s*تاريخ العملية\\s*:?\\s*([0-9]{1,2}:[0-9]{2})\\s+([0-9]{2})-([0-9]{2})-([0-9]{2})"
            + "\\s*رقم العملية\\s*:?\\s*([0-9]{4,40})\\s*[.]?\\s*$");

    /**
     * The one-line variants. His inbox writes the same receipt with a semicolon instead of a full
     * stop, an integer amount instead of a decimal one, and «رصيد محفظتك» where another message says
     * «رصيد حسابك فى فودافون كاش». The strict patterns above need the exact receipt; these read the
     * movement itself, so a change of punctuation cannot turn a payment into an unreadable message
     * or, worse, a balance notice into spending.
     */
    private static final String LOOSE_MONEY = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String LOOSE_PHONE = "((?:\\+20|0020|0)?1[0-9]{9})";
    private static final Pattern LOOSE_CREDIT = Pattern.compile(
            "تم استلام مبلغ\\s*" + LOOSE_MONEY + "\\s*جنيه\\s*من رقم\\s*" + LOOSE_PHONE);
    private static final Pattern LOOSE_DEBIT = Pattern.compile(
            "تم تحويل\\s*" + LOOSE_MONEY + "\\s*جنيه\\s*لرقم\\s*" + LOOSE_PHONE);
    private static final Pattern LOOSE_TOPUP = Pattern.compile(
            "تم شحن رصيد(?: موبايلك)?\\s*ب\\s*" + LOOSE_MONEY + "\\s*(?:ج|جنيه)?");
    private static final Pattern LOOSE_CHARGED = Pattern.compile(
            "وخصم\\s*" + LOOSE_MONEY + "\\s*(?:ج|جنيه)?");
    private static final Pattern ANY_BALANCE = Pattern.compile(
            "(?:رصيد (?:محفظتك|حسابك (?:ف[ىي] )?فودافون كاش)|رصيدك) الحالي\\s*:?\\s*"
                    + LOOSE_MONEY + "\\s*(?:جنيه|ج)?");
    /** «تم سحب مبلغ ٢٠٠.٠٠ جنيه من محفظة فودافون كاش»: cash taken out of the wallet. */
    private static final Pattern LOOSE_WITHDRAW = Pattern.compile(
            "تم سحب(?: مبلغ)?\\s*" + LOOSE_MONEY + "\\s*جنيه\\s*من محفظة");
    /** «تم دفع ٤٥.٠٠ جنيه بنجاح ل<تاجر>»: the wallet paid a merchant. */
    private static final Pattern LOOSE_PAY = Pattern.compile(
            "تم دفع\\s*" + LOOSE_MONEY + "\\s*جنيه\\s*بنجاح\\s*ل([^;\\n.]*)");
    /** The English receipt: "Received EGP50 from 0020... to Mobile Account Number 0842". */
    private static final Pattern ENGLISH_RECEIVED = Pattern.compile(
            "Received EGP\\s*" + LOOSE_MONEY + "\\s*from\\s*([0-9]+)", Pattern.CASE_INSENSITIVE);
    /** «تم إيداع ١٠٠.٠٠ جنيه»: money arriving into the wallet. */
    private static final Pattern LOOSE_DEPOSIT = Pattern.compile(
            "تم إيداع(?: مبلغ)?\\s*" + LOOSE_MONEY + "\\s*جنيه");
    private static final Pattern ANY_CLOCK = Pattern.compile(
            "(?:تاريخ العملية)\\s*:?\\s*([0-9]{1,2}:[0-9]{2})\\s*([0-9]{2}-[0-9]{2}-[0-9]{2})");
    private static final Pattern ANY_REFERENCE = Pattern.compile(
            "رقم العملية\\s*:?\\s*([0-9]{4,40})");

    /** True when the message reports a movement of money, not just the balance that followed it. */
    static boolean movesMoney(String text) {
        return LOOSE_CREDIT.matcher(text).find() || LOOSE_DEBIT.matcher(text).find()
                || LOOSE_TOPUP.matcher(text).find() || LOOSE_DEPOSIT.matcher(text).find()
                || LOOSE_WITHDRAW.matcher(text).find() || LOOSE_PAY.matcher(text).find()
                || ENGLISH_RECEIVED.matcher(text).find();
    }

    static SmsParser.Result parseLoose(String text) {
        Matcher credit = LOOSE_CREDIT.matcher(text);
        if (credit.find()) {
            long cents = Fmt.parseCents(credit.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_credit", "in");
            r.amountCents = cents;
            r.counterpartyPhone = phone(credit.group(2));
            r.payee = r.counterpartyPhone;
            r.category = "دخل آخر";
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        Matcher english = ENGLISH_RECEIVED.matcher(text);
        if (english.find()) {
            long cents = Fmt.parseCents(english.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_credit", "in");
            r.amountCents = cents;
            r.counterpartyPhone = phone(english.group(2));
            r.payee = r.counterpartyPhone;
            r.category = "دخل آخر";
            return r;
        }
        Matcher withdraw = LOOSE_WITHDRAW.matcher(text);
        if (withdraw.find()) {
            long cents = Fmt.parseCents(withdraw.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_withdraw", "out");
            r.amountCents = cents;
            r.merchant = "سحب من المحفظة";
            r.category = "سحب نقدي";
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        Matcher pay = LOOSE_PAY.matcher(text);
        if (pay.find()) {
            long cents = Fmt.parseCents(pay.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_payment", "out");
            r.amountCents = cents;
            r.merchant = pay.group(2).trim();
            r.category = "";
            r.needsCategory = true;
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        Matcher deposit = LOOSE_DEPOSIT.matcher(text);
        if (deposit.find()) {
            long cents = Fmt.parseCents(deposit.group(1));
            if (cents <= 0) {
                return null;
            }
            // Money arriving into the wallet. Where it came from decides whether it is income or
            // his own money moving, so the nature is left for the review to ask, not guessed here.
            SmsParser.Result r = base("vodafone_wallet_credit", "in");
            r.amountCents = cents;
            r.category = "دخل آخر";
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        Matcher debit = LOOSE_DEBIT.matcher(text);
        if (debit.find()) {
            long cents = Fmt.parseCents(debit.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_debit", "out");
            r.amountCents = cents;
            r.counterpartyPhone = phone(debit.group(2));
            r.payee = r.counterpartyPhone;
            r.category = "تحويلات";
            Matcher fee = Pattern.compile("مصاريف الخدمة\\s*" + LOOSE_MONEY + "\\s*جنيه").matcher(text);
            if (fee.find()) {
                r.feeCents = Fmt.parseCents(fee.group(1));
            }
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        Matcher topup = LOOSE_TOPUP.matcher(text);
        if (topup.find()) {
            long cents = Fmt.parseCents(topup.group(1));
            if (cents <= 0) {
                return null;
            }
            SmsParser.Result r = base("vodafone_wallet_topup", "out");
            // What left the wallet is the charged figure, tax included; the face value is not.
            Matcher charged = LOOSE_CHARGED.matcher(text);
            r.amountCents = charged.find() ? Fmt.parseCents(charged.group(1)) : cents;
            if (r.amountCents <= 0) {
                r.amountCents = cents;
            }
            r.merchant = "شحن موبايل";
            r.category = "فواتير";
            r.subcategory = "موبايل وإنترنت";
            Matcher bal = ANY_BALANCE.matcher(text);
            if (bal.find()) {
                r.balanceCents = Fmt.parseCents(bal.group(1));
            }
            return r;
        }
        return null;
    }

    /** A message that only reports the balance: a reconciliation, never a transaction. */
    static SmsParser.Result parseBalanceOnly(String text) {
        if (movesMoney(text)) {
            return null;
        }
        Matcher bal = ANY_BALANCE.matcher(text);
        if (!bal.find()) {
            return null;
        }
        long cents = Fmt.parseCents(bal.group(1));
        if (cents < 0) {
            return null;
        }
        SmsParser.Result r = base("vodafone_wallet_balance", "");
        r.balanceCents = cents;
        Matcher clock = ANY_CLOCK.matcher(text);
        Matcher ref = ANY_REFERENCE.matcher(text);
        if (clock.find()) {
            r.happenedAt = SmsParser.bankEventTime(clock.group(2) + " " + clock.group(1), true);
            r.hasTime = r.happenedAt > 0;
        }
        if (ref.find()) {
            r.reference = ref.group(1);
        }
        return r;
    }

    static SmsParser.Result parse(String text) {
        Matcher topup = TOPUP.matcher(text);
        if (topup.find()) {
            SmsParser.Result r = base("vodafone_wallet_topup", "out");
            r.amountCents = Fmt.parseCents(topup.group(3));
            r.counterpartyPhone = phone(topup.group(2));
            r.balanceCents = Fmt.parseCents(topup.group(4));
            r.category = "فواتير";
            r.subcategory = "موبايل وإنترنت";
            r.merchant = "شحن موبايل";
            return r.amountCents > 0 ? r : null;
        }
        Matcher snapshot = BALANCE_ONLY.matcher(text);
        if (snapshot.matches()) {
            SmsParser.Result r = base("vodafone_wallet_balance", "");
            r.balanceCents = Fmt.parseCents(snapshot.group(1));
            r.happenedAt = SmsParser.bankEventTime(snapshot.group(5) + "/" + snapshot.group(4)
                    + "/20" + snapshot.group(3) + " " + snapshot.group(2), true);
            r.hasTime = r.happenedAt > 0;
            r.reference = snapshot.group(6);
            return r.hasTime ? r : null;
        }
        Matcher credit = CREDIT.matcher(text), debit = DEBIT.matcher(text), balance = BALANCE.matcher(text),
                clock = CLOCK.matcher(text), reference = REFERENCE.matcher(text);
        boolean incoming = credit.find(), outgoing = debit.find();
        if (incoming == outgoing || !clock.find() || !reference.find() || (incoming && !balance.find())) return null;
        long when = SmsParser.bankEventTime(clock.group(4) + "/" + clock.group(3) + "/20" + clock.group(2)
                + " " + clock.group(1), true);
        long amount = Fmt.parseCents(incoming ? credit.group(1) : debit.group(1));
        if (amount <= 0 || when <= 0) return null;
        SmsParser.Result r = new SmsParser.Result();
        r.amountCents = amount;
        r.balanceCents = Fmt.parseCents(incoming ? balance.group(1) : debit.group(4));
        r.happenedAt = when;
        r.hasTime = true;
        r.reference = reference.group(1);
        r.counterpartyPhone = phone(incoming ? credit.group(2) : debit.group(2));
        if (incoming) {
            r.payee = r.merchant = credit.group(3).trim();
            r.accountMask = r.account = phone(credit.group(4));
        } else {
            r.feeCents = Fmt.parseCents(debit.group(3));
        }
        r.direction = incoming ? "in" : "out";
        r.kind = incoming ? "vodafone_wallet_credit" : "vodafone_wallet_debit";
        r.patternId = "vodafone-cash";
        r.patternLabel = r.wallet = "فودافون كاش";
        r.category = incoming ? "دخل آخر" : "تحويلات";
        r.method = "محفظة";
        return r;
    }

    private static SmsParser.Result base(String kind, String direction) {
        SmsParser.Result r = new SmsParser.Result();
        r.kind = kind;
        r.direction = direction;
        r.method = "محفظة";
        r.patternId = "vodafone-cash";
        r.patternLabel = r.wallet = "فودافون كاش";
        return r;
    }

    static String phone(String input) {
        if (input == null) return "";
        String p = Fmt.latin(input).replaceAll("[\\s()-]", "");
        if (p.startsWith("+20")) p = "0" + p.substring(3);
        if (p.startsWith("0020")) p = "0" + p.substring(4);
        return p.matches("01[0-9]{9}") ? p : "";
    }
}
