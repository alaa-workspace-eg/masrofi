package eg.alaa.masareefy;

import android.content.Context;

import java.security.MessageDigest;

/** Turns a raw SMS into a pending expense that the user confirms with one tap. */
public final class SmsIngest {

    private SmsIngest() {
    }

    /** What became of one message, so a scan can tell a duplicate from a message it could not read. */
    public static final int STORED = 1;
    public static final int DUPLICATE = 2;
    public static final int SKIPPED = 3;
    public static final int UNPARSED = 4;

    /**
     * A message the templates cannot read is kept, not dropped: it stays in the unreadable queue
     * until he deals with it. A live arrival also raises one notification at once, so it never
     * waits for the next time he opens the app. A scan he started himself only fills the queue,
     * because a hundred old messages must not become a hundred notifications.
     */
    private static void keepUnreadable(Context ctx, ExpenseDb db, String address, String body,
                                       long when, boolean scan) {
        if (ctx == null) {
            return;
        }
        boolean owned = false;
        ExpenseDb local = db;
        if (local == null) {
            local = new ExpenseDb(ctx);
            owned = true;
        }
        long id;
        try {
            id = local.saveUnreadable(address, body, when <= 0 ? System.currentTimeMillis() : when);
        } finally {
            if (owned) {
                local.close();
            }
        }
        if (id > 0 && !scan) {
            Notify.post(ctx, Notify.ID_UNREADABLE,
                    ctx.getString(R.string.notify_unreadable_title),
                    ctx.getString(R.string.notify_unreadable_body),
                    UnreadableActivity.class);
        }
    }

    public static boolean store(Context ctx, ExpenseDb db, SmsParser parser,
                                String address, String body, long when) {
        return store(ctx, db, parser, address, body, when, false);
    }

    /** force: a scan he started himself reads the period he picked, whatever the auto switch says. */
    public static boolean store(Context ctx, ExpenseDb db, SmsParser parser,
                                String address, String body, long when, boolean force) {
        return storeStatus(ctx, db, parser, address, body, when, force) == STORED;
    }

    /**
     * The whole outcome of one message. A message that was already recorded is a DUPLICATE, not a
     * failure: the old boolean made both look the same, so a second scan showed every message it
     * had already filed under "رسائل مش مفهومة", which is how that list filled with charges the app
     * had in fact understood.
     */
    public static int storeStatus(Context ctx, ExpenseDb db, SmsParser parser,
                                  String address, String body, long when, boolean force) {
        if (body == null || body.trim().length() == 0) {
            return SKIPPED;
        }
        if (SmsNoise.rejected(body)) {
            // Never a transaction: no booking, no queue, no notification.
            return SKIPPED;
        }
        boolean walletShape = (body.contains("رصيد حسابك") && body.contains("فودافون كاش"))
                || body.contains("من محفظة");
        if ((!force && !SmsSettings.auto(ctx)) || (!walletShape && !SmsSettings.matches(ctx, body))) {
            // The keyword gate keeps adverts out, but it is also what would silently drop a bank
            // whose wording the app has never seen. A money-shaped message with none of the advert
            // words goes to the queue for him to look at instead of vanishing.
            if (!walletShape && SmsSettings.unknownFinancial(body)) {
                keepUnreadable(ctx, db, address, body, when, force);
            }
            return SKIPPED;
        }
        SmsParser p = parser == null ? SmsParser.from(ctx) : parser;
        SmsParser.Result r = p.parse(address, body);
        if (r != null && r.statement != null) {
            boolean needsClose = db == null;
            ExpenseDb local = needsClose ? new ExpenseDb(ctx) : db;
            try {
                int status = local.saveBankCardStatement(r.account, r.cardLast4, r.statement, when);
                if (status == STORED) MainActivity.refreshIfVisible();
                return status;
            } finally { if (needsClose) local.close(); }
        }
        if (r == null || (r.amountCents <= 0 && !"vodafone_wallet_balance".equals(r.kind))) {
            keepUnreadable(ctx, db, address, body, when, force);
            return UNPARSED;
        }
        PendingExpense pe = new PendingExpense();
        pe.amountCents = r.amountCents;
        pe.feeCents = r.feeCents;
        pe.installmentMonthly = r.installmentMonthly;
        pe.installmentDue = r.installmentDue;
        pe.installmentCount = r.installmentCount;
        pe.merchant = r.merchant;
        pe.sender = r.senderLabel;
        pe.cardLast4 = r.cardLast4;
        pe.method = r.method;
        pe.category = r.category;
        pe.rawBody = body;
        pe.receivedAt = when <= 0 ? System.currentTimeMillis() : when;
        pe.patternLabel = r.patternLabel;
        pe.payee = r.payee;
        pe.counterpartyPhone = r.counterpartyPhone;
        pe.reference = r.reference;
        pe.account = r.account;
        pe.balanceCents = r.balanceCents;
        pe.happenedAt = r.happenedAt;
        pe.kind = r.kind;
        pe.direction = r.direction;
        pe.hasTime = r.hasTime;
        pe.wallet = r.wallet;
        pe.availableLimitCents = r.availableLimitCents;
        pe.subcategory = r.subcategory;
        pe.needsCategory = r.needsCategory;
        pe.cardType = r.cardType;
        if ("in".equals(r.direction) && "transfer".equals(r.kind)) {
            pe.category = "تحويلات";
        }
        pe.sourceHash = hash(address + "|" + body + "|" + pe.receivedAt, "MD5");

        boolean owned = false;
        if (db == null) {
            db = new ExpenseDb(ctx);
            owned = true;
        }
        if (pe.kind.startsWith("instant_transfer_") && pe.payee.matches("[0-9* ]{4,24}")) {
            Account other = db.accountByMask(pe.payee);
            Account source = db.accountByMask(pe.account);
            if (other != null && source != null && other.id != source.id) pe.kind = "transfer";
        }
        if (pe.kind.startsWith("vodafone_wallet_") && pe.account.isEmpty()) {
            Account wallet = db.smsAccount(pe);
            if (wallet != null) pe.account = VodafoneCashSms.phone(wallet.mask);
        }
        String rule = db.categoryForMerchant(pe.merchant);
        if (rule != null && rule.length() > 0) {
            pe.category = rule;
        }
        // The balance in the message is the one after the movement. What the account held before,
        // plus or minus this amount, has to equal it; when it does not, something in the reading
        // is wrong and the row says so in the queue rather than entering a figure to be trusted.
        pe.balanceMismatch = balanceDoesNotAddUp(pe, accountFor(pe, db));
        long id;
        try {
            String sender = normalize(address);
            String exact = hash(sender + "|" + normalize(body));
            id = db.captureSms(pe, eventKey(pe, sender), exact);
        } finally {
            if (owned) db.close();
        }
        if (id > 0) {
            MainActivity.refreshIfVisible();
            return STORED;
        }
        return DUPLICATE;
    }

    /** The account this message is about, if he has one that matches it. */
    static Account accountFor(PendingExpense p, ExpenseDb db) {
        Account acc = db.smsAccount(p);
        if (acc == null) {
            acc = db.accountByMask(p.account);
        }
        if (acc == null) {
            acc = db.accountByMask(p.cardLast4);
        }
        return acc;
    }

    /**
     * True only when the message and the account both state a balance and the two sides do not
     * reconcile. A credit card states an available limit rather than a running balance, so it is
     * never judged this way; neither is a message that names no balance at all.
     */
    static boolean balanceDoesNotAddUp(PendingExpense p, Account acc) {
        if (acc == null || p.balanceCents <= 0 || acc.balanceCents == 0) {
            return false;
        }
        if (acc.limitCents > 0 || acc.isCredit()) {
            return false;
        }
        long expected = "in".equals(p.direction)
                ? acc.balanceCents + p.amountCents
                : acc.balanceCents - p.amountCents;
        return expected != p.balanceCents;
    }

    /** Match alternate wording only with evidence of the same operation, never amount alone. */
    static String eventKey(PendingExpense p, String sender) {
        String ac = normalize(p.account);
        if (ac.isEmpty()) ac = normalize(p.cardLast4);
        if (ac.isEmpty() && "vodafone_wallet_debit".equals(p.kind)) ac = "vodafone-unbound";
        if (ac.isEmpty() || sender.isEmpty()) return "";
        String who = normalize(p.payee.isEmpty() ? p.merchant : p.payee);
        String ref = normalize(p.reference);
        String evidence = !ref.isEmpty() ? "ref:" + ref
                : (p.hasTime && p.happenedAt > 0 && !who.isEmpty()
                        ? "time:" + p.happenedAt + "|" + who : "");
        if (evidence.isEmpty()) return "";
        return hash(sender + "|" + ac + "|" + p.amountCents + "|" + p.direction
                + "|" + p.kind + "|" + evidence);
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    private static String hash(String s) {
        return hash(s, "SHA-256");
    }

    private static String hash(String s, String algorithm) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                sb.append(String.format("%02x", Byte.valueOf(d[i])));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
