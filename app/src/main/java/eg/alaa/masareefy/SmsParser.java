package eg.alaa.masareefy;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pattern-based SMS parser. Every rule lives in assets/sms_patterns.json so a new bank
 * format can be added by editing that file only, without touching Java code.
 */
public class SmsParser {

    public static class Result {
        public long amountCents;
        public long feeCents;
        public long installmentMonthly, installmentDue;
        public int installmentCount;
        BankCardStatement statement;
        public String merchant = "";
        public String cardLast4 = "";
        public String method = "";
        public String category = "";
        public String senderLabel = "";
        /** Which bank pattern matched, so the review row can say so. */
        public String patternLabel = "";
        public String patternId = "";
        public String payee = "";
        public String counterpartyPhone = "";
        public String reference = "";
        public String account = "";
        public long balanceCents;
        public long happenedAt;
        /** True when the text cannot say what was bought, so the review screen must ask. */
        public boolean needsCategory;
        /** Set when the merchant code matched the biller table. */
        public String subcategory = "";
        /** The wallet the card was charged through, e.g. CIB Pay. */
        public String wallet = "";
        /** Card available limit: never money he has, and never compared to a balance. */
        public long availableLimitCents;
        /** False when the message carried only a date: the screen then shows a date, not a time. */
        public boolean hasTime;
        /** "transfer" when the money went to a person rather than a shop. */
        public String kind = "";
        public String direction = "out";
        /** "debit" carries a balance, "credit" carries an available limit. Never mixed. */
        public String cardType = "";
        /** The masked number exactly as the bank wrote it, e.g. ********6621. */
        public String accountMask = "";
    }

    /**
     * One bank's wording, as a regex plus the names of its groups in order. Kept as data so his
     * other banks are added by editing the asset, not the code.
     */
    private static class BankRule {
        String[] groups = new String[0];
        Pattern regex;
        String category = "";
        String direction = "out";
        String kind = "";
        String cardType = "";
    }

    private static class BankPattern {
        String id = "";
        String label = "";
        final List<BankRule> rules = new ArrayList<BankRule>();
    }

    private static class Sender {
        String label = "";
        String method = "";
        List<String> addresses = new ArrayList<String>();
    }

    private final List<Pattern> amountRules = new ArrayList<Pattern>();
    private final List<Pattern> cardRules = new ArrayList<Pattern>();
    private final List<Pattern> merchantRules = new ArrayList<Pattern>();
    private final List<String> ignoreKeywords = new ArrayList<String>();
    private final List<String[]> categoryRules = new ArrayList<String[]>();
    private final List<Sender> senders = new ArrayList<Sender>();
    private final List<BankPattern> bankPatterns = new ArrayList<BankPattern>();
    /** Biller codes ("WE-FBB-Pre") to a display name, category and subcategory. */
    private final List<String[]> billers = new ArrayList<String[]>();
    /** Payment networks (Fawry and friends): the outlet is known, what he bought is not. */
    private final List<String[]> aggregators = new ArrayList<String[]>();
    /** Transliterated merchant codes to the Arabic name, category and subcategory. */
    private final List<String[]> merchants = new ArrayList<String[]>();
    /** Preamble and hotline tails, stripped before any pattern is tried. */
    private final List<Pattern> noisePatterns = new ArrayList<Pattern>();
    /** Hotline number to the bank pattern it belongs to, for messages with no other marker. */
    private final List<String[]> hotlines = new ArrayList<String[]>();
    private String defaultMethod = "";
    private String defaultCategory = "";
    private boolean loaded = false;

    public boolean isLoaded() {
        return loaded;
    }

    public static SmsParser from(Context ctx) {
        SmsParser p = new SmsParser();
        try {
            InputStream in = ctx.getAssets().open("sms_patterns.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            p.load(new JSONObject(new String(bo.toByteArray(), "UTF-8")));
        } catch (Exception e) {
            p.loaded = false;
        }
        return p;
    }

    private void load(JSONObject o) throws Exception {
        defaultMethod = o.optString("defaultMethod", "كارت");
        defaultCategory = o.optString("defaultCategory", "أخرى");

        JSONArray am = o.optJSONArray("amountRules");
        for (int i = 0; am != null && i < am.length(); i++) {
            amountRules.add(Pattern.compile(am.getString(i), Pattern.CASE_INSENSITIVE));
        }
        JSONArray cd = o.optJSONArray("cardRules");
        for (int i = 0; cd != null && i < cd.length(); i++) {
            cardRules.add(Pattern.compile(cd.getString(i), Pattern.CASE_INSENSITIVE));
        }
        JSONArray mc = o.optJSONArray("merchantRules");
        for (int i = 0; mc != null && i < mc.length(); i++) {
            merchantRules.add(Pattern.compile(mc.getString(i), Pattern.CASE_INSENSITIVE));
        }
        JSONArray ig = o.optJSONArray("ignoreKeywords");
        for (int i = 0; ig != null && i < ig.length(); i++) {
            ignoreKeywords.add(ig.getString(i).toLowerCase());
        }
        JSONArray cats = o.optJSONArray("categoryRules");
        for (int i = 0; cats != null && i < cats.length(); i++) {
            JSONObject c = cats.getJSONObject(i);
            JSONArray kw = c.getJSONArray("keywords");
            String[] row = new String[kw.length() + 1];
            row[0] = c.getString("category");
            for (int k = 0; k < kw.length(); k++) {
                row[k + 1] = kw.getString(k).toLowerCase();
            }
            categoryRules.add(row);
        }
        JSONArray bp = o.optJSONArray("bankPatterns");
        for (int i = 0; bp != null && i < bp.length(); i++) {
            JSONObject b = bp.getJSONObject(i);
            BankPattern pat = new BankPattern();
            pat.id = b.optString("id");
            pat.label = b.optString("label");
            JSONArray rules = b.optJSONArray("rules");
            for (int r = 0; rules != null && r < rules.length(); r++) {
                JSONObject ro = rules.getJSONObject(r);
                BankRule rule = new BankRule();
                rule.category = ro.optString("category");
                rule.direction = ro.optString("direction", "out");
                rule.kind = ro.optString("kind");
                rule.cardType = ro.optString("cardType");
                JSONArray g = ro.optJSONArray("groups");
                if (g != null) {
                    rule.groups = new String[g.length()];
                    for (int k = 0; k < g.length(); k++) {
                        rule.groups[k] = g.getString(k);
                    }
                }
                try {
                    rule.regex = Pattern.compile(ro.getString("regex"), Pattern.CASE_INSENSITIVE);
                } catch (Exception bad) {
                    // One malformed rule must not take the whole pattern set down with it.
                    continue;
                }
                pat.rules.add(rule);
            }
            bankPatterns.add(pat);
        }
        JSONArray bl = o.optJSONArray("billers");
        for (int i = 0; bl != null && i < bl.length(); i++) {
            JSONObject b = bl.getJSONObject(i);
            billers.add(new String[]{b.optString("token"), b.optString("name"),
                    b.optString("category"), b.optString("subcategory")});
        }
        JSONArray ag = o.optJSONArray("aggregators");
        for (int i = 0; ag != null && i < ag.length(); i++) {
            JSONObject a = ag.getJSONObject(i);
            aggregators.add(new String[]{a.optString("token"), a.optString("name")});
        }
        JSONArray km = o.optJSONArray("merchants");
        for (int i = 0; km != null && i < km.length(); i++) {
            JSONObject m = km.getJSONObject(i);
            merchants.add(new String[]{m.optString("token"), m.optString("name"),
                    m.optString("category"), m.optString("subcategory")});
        }
        JSONArray nz = o.optJSONArray("noisePatterns");
        for (int i = 0; nz != null && i < nz.length(); i++) {
            try {
                noisePatterns.add(Pattern.compile(nz.getString(i)));
            } catch (Exception bad) {
                // a bad noise rule is skipped, never fatal
            }
        }
        JSONArray hl = o.optJSONArray("hotlines");
        for (int i = 0; hl != null && i < hl.length(); i++) {
            JSONObject h = hl.getJSONObject(i);
            hotlines.add(new String[]{h.optString("number"), h.optString("pattern")});
        }
        JSONArray sn = o.optJSONArray("senders");
        for (int i = 0; sn != null && i < sn.length(); i++) {
            JSONObject s = sn.getJSONObject(i);
            Sender snd = new Sender();
            snd.label = s.optString("label", "");
            snd.method = s.optString("method", defaultMethod);
            JSONArray ad = s.getJSONArray("addresses");
            for (int k = 0; k < ad.length(); k++) {
                snd.addresses.add(normalizeAddress(ad.getString(k)));
            }
            senders.add(snd);
        }
        loaded = true;
    }

    public Result parse(String address, String body) {
        if (!loaded || body == null || body.trim().length() == 0) {
            return null;
        }
        String text = normalizeDigits(body);
        // A one-time code, an activation notice or an advert is not money, whatever numbers it
        // carries. Checked before every pattern so no rule can book one by accident.
        if (SmsNoise.rejected(text)) {
            return null;
        }
        SmsParser.Result wallet = VodafoneCashSms.parse(text);
        if (wallet != null) return wallet;
        SmsParser.Result looseWallet = VodafoneCashSms.parseLoose(text);
        if (looseWallet != null) return looseWallet;
        SmsParser.Result otherWallet = WalletSms.parse(text);
        if (otherWallet != null) return otherWallet;
        // A balance notice is a reconciliation. It must never fall through to the amount rules
        // below, which would book the balance itself as spending.
        SmsParser.Result balanceOnly = VodafoneCashSms.parseBalanceOnly(text);
        if (balanceOnly != null) return balanceOnly;
        String rawBody = text;
        String lower = text.toLowerCase();

        // A stray short first line ("EG", a carrier tag) sits above the real body, and a trailing
        // link is noise that is never opened.
        for (int i = 0; i < noisePatterns.size(); i++) {
            text = noisePatterns.get(i).matcher(text).replaceAll(" ");
        }
        String stripped = stripLeadingTag(text);
        Result bank = parseBankPattern(stripped, rawBody);
        if (bank != null) {
            if (("transfer".equals(bank.kind) || "instant_transfer_debit".equals(bank.kind))
                    && "out".equals(bank.direction)) {
                bank.feeCents = explicitTransferFee(rawBody);
            }
            return bank;
        }
        text = stripped;

        for (int i = 0; i < ignoreKeywords.size(); i++) {
            if (lower.contains(ignoreKeywords.get(i))) {
                return null;
            }
        }

        if (text.contains("رصيد") && !movesMoney(text)) {
            // Nothing here says money moved; the figure is the balance that followed it.
            return null;
        }
        long cents = -1L;
        for (int i = 0; i < amountRules.size(); i++) {
            Matcher m = amountRules.get(i).matcher(text);
            if (m.find()) {
                long v = Fmt.parseCents(m.group(1));
                if (v > 0) {
                    cents = v;
                    break;
                }
            }
        }
        if (cents <= 0) {
            return null;
        }

        Result r = new Result();
        r.amountCents = cents;

        Sender snd = matchSender(address);
        r.senderLabel = (snd != null && snd.label.length() > 0) ? snd.label : (address == null ? "" : address);
        r.method = (snd != null && snd.method.length() > 0) ? snd.method : defaultMethod;

        for (int i = 0; i < cardRules.size(); i++) {
            Matcher m = cardRules.get(i).matcher(text);
            if (m.find()) {
                r.cardLast4 = m.group(1);
                break;
            }
        }

        for (int i = 0; i < merchantRules.size(); i++) {
            Matcher m = merchantRules.get(i).matcher(text);
            if (m.find()) {
                String cand = cleanMerchant(m.group(1));
                if (cand.length() > 0 && !isNumeric(cand)) {
                    r.merchant = cand;
                    break;
                }
            }
        }

        r.category = categoryFor(text, defaultCategory);
        return r;
    }

    /** The verbs that mean money actually moved, used by the balance guard. */
    private static boolean movesMoney(String text) {
        String[] verbs = {"تم خصم", "تم شراء", "تم سداد", "تم تحويل", "تم استلام", "تم دفع",
                "تم إيداع", "تم سحب", "تم رد", "تم تقسيط", "عملية شراء", "سحب صراف",
                "تحويل لحظي", "قيد راتب", "debited", "credited", "purchase", "withdrew"};
        String low = text.toLowerCase();
        for (int i = 0; i < verbs.length; i++) {
            if (low.contains(verbs[i])) {
                return true;
            }
        }
        return false;
    }

    private static final Pattern FEE = Pattern.compile(
            "(?:^|[\\s،,;])(?:رسوم(?:\\s+(?:التحويل|الخدمة))?|عمولة(?:\\s+التحويل)?|(?:transfer\\s+)?fees?)"
                    + "\\s*[:=]?\\s*(?:بقيمة\\s+|بمبلغ\\s+|of\\s+)?"
                    + "(?:(?:EGP|ج\\.م|جم|جنيه)\\s*)?([0-9]+(?:[.,][0-9]{1,2})?)(?![0-9]|[.,][0-9])"
                    + "\\s*(?:(EGP|ج\\.م|جم|جنيه)\\b|(قرش|قروش|piasters?)\\b)?(?=$|[\\s،,;.])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** A fee must be explicitly labelled on a recognized outgoing transfer. */
    static long explicitTransferFee(String text) {
        Matcher m = FEE.matcher(normalizeDigits(text));
        long found = 0;
        while (m.find()) {
            String numeric = m.group(1).replace(',', '.');
            try {
                java.math.BigDecimal value = new java.math.BigDecimal(numeric);
                long candidate = (m.group(3) == null ? value.movePointRight(2) : value).longValueExact();
                if (candidate <= 0) continue;
                if (found > 0 && candidate != found) return 0; // Distinct amounts need review.
                found = candidate;
            } catch (ArithmeticException ignored) { return 0; }
        }
        return found;
    }

    /** Merchant keywords to a category, shared by the bank patterns and the older rules. */
    private String categoryFor(String text, String fallback) {
        String lower = text.toLowerCase();
        for (int i = 0; i < categoryRules.size(); i++) {
            String[] row = categoryRules.get(i);
            for (int k = 1; k < row.length; k++) {
                if (row[k].length() > 0 && lower.contains(row[k])) {
                    return row[0];
                }
            }
        }
        return fallback;
    }

    /** Drops a leading line that carries no digits and no meaning, e.g. a lone "EG". */
    private static String stripLeadingTag(String text) {
        int nl = text.indexOf('\n');
        if (nl < 0) {
            return text;
        }
        String first = text.substring(0, nl).trim();
        if (first.length() <= 4 && !first.matches(".*\\d.*")) {
            return text.substring(nl + 1).trim();
        }
        return text;
    }

    private Result parseBankPattern(String text, String rawForHotline) {
        List<BankPattern> order = orderedByHotline(rawForHotline);
        for (int i = 0; i < order.size(); i++) {
            BankPattern pat = order.get(i);
            for (int r = 0; r < pat.rules.size(); r++) {
                BankRule rule = pat.rules.get(r);
                Matcher m = rule.regex.matcher(text);
                if (!m.find()) {
                    continue;
                }
                Result res = new Result();
                res.patternId = pat.id;
                res.patternLabel = pat.label;
                res.category = rule.category.length() == 0 ? defaultCategory : rule.category;
                res.direction = "auto".equals(rule.direction) ? "out" : rule.direction;
                res.kind = rule.kind;
                res.cardType = rule.cardType;
                res.method = defaultMethod;
                String statementPeriod = "", statementDay = "";
                long statementMinimum = -1;
                for (int g = 0; g < rule.groups.length && g + 1 <= m.groupCount(); g++) {
                    String name = rule.groups[g];
                    String value = m.group(g + 1);
                    if (value == null) {
                        continue;
                    }
                    value = value.trim();
                    if ("verb".equals(name)) {
                        // Only a verb that is unambiguous about the side: debited/credited, تنفيذ/اضافة.
                        String w = value.toLowerCase();
                        res.direction = (w.contains("debited") || w.contains("تنفيذ")
                                || w.contains("مدين") || w.contains("خصم")) ? "out" : "in";
                    } else if ("amount".equals(name)) {
                        long v = Fmt.parseCents(value);
                        if (v > 0) {
                            res.amountCents = v;
                        }
                    } else if ("balance".equals(name)) {
                        long v = Fmt.parseCents(value);
                        if (v >= 0) {
                            res.balanceCents = v;
                        }
                    } else if ("card_last4".equals(name)) {
                        res.cardLast4 = value;
                        if ("credit".equals(rule.cardType)) {
                            res.account = value;
                            res.accountMask = value;
                        }
                    } else if ("wallet".equals(name)) {
                        res.wallet = value.trim();
                    } else if ("limit".equals(name)) {
                        long v = Fmt.parseCents(trimTrailing(value));
                        if (v >= 0) {
                            res.availableLimitCents = v;
                        }
                    } else if ("merchant".equals(name)) {
                        if ("cib_debit_purchase".equals(rule.kind)) {
                            res.merchant = value;
                            res.payee = value;
                            if (value.contains("شحن موبايل")) {
                                res.category = "فواتير";
                                res.subcategory = "موبايل وإنترنت";
                            }
                            continue;
                        }
                        String[] biller = matchBiller(value);
                        String[] aggregator = biller == null ? matchAggregator(value) : null;
                        String[] known = biller == null && aggregator == null
                                ? matchKnownMerchant(value) : null;
                        if (known != null) {
                            res.merchant = known[1];
                            res.payee = known[1];
                            res.category = known[2];
                            res.subcategory = known[3];
                        } else if (aggregator != null) {
                            String outlet = value.substring(value.toLowerCase()
                                    .indexOf(aggregator[0].toLowerCase()) + aggregator[0].length()).trim();
                            res.merchant = outlet.length() == 0 ? aggregator[1] : outlet;
                            res.payee = res.merchant;
                            // What he paid at the counter is not in the text: ask, never guess.
                            res.category = "";
                            res.needsCategory = true;
                        } else if (biller != null) {
                            res.merchant = biller[1];
                            res.payee = biller[1];
                            res.category = biller[2];
                            res.subcategory = biller[3];
                        } else {
                            String nm = normaliseMerchant(value);
                            res.merchant = nm;
                            res.payee = nm;
                        }
                    } else if ("payee".equals(name)) {
                        res.payee = value;
                        res.merchant = value;
                    } else if ("reference".equals(name)) {
                        res.reference = value;
                    } else if ("account".equals(name) || "account_out".equals(name)
                            || "account_in".equals(name)) {
                        res.account = value;
                        res.accountMask = value;
                        res.cardLast4 = last4(value);
                    } else if ("statement_period".equals(name)) {
                        statementPeriod = value;
                    } else if ("statement_day".equals(name)) {
                        statementDay = value;
                    } else if ("statement_minimum".equals(name)) {
                        statementMinimum = Fmt.parseCents(value);
                    } else if ("installment_monthly".equals(name)) {
                        res.installmentMonthly = Fmt.parseCents(value);
                    } else if ("installment_count".equals(name)) {
                        res.installmentCount = Integer.parseInt(value);
                    } else if ("installment_due".equals(name)) {
                        res.installmentDue = bankEventTime(value, false);
                    } else if ("event_time".equals(name)) {
                        res.happenedAt = bankEventTime(value, true);
                        res.hasTime = res.happenedAt > 0;
                    } else if ("time".equals(name)) {
                        res.happenedAt = mergeDate(res.happenedAt, name, value);
                        res.hasTime = true;
                    } else if ("date".equals(name)) {
                        res.happenedAt = mergeDate(res.happenedAt, name, value);
                    }
                }
                if ("cib-credit-card".equals(res.patternId)) {
                    java.util.List<String> columns = java.util.Arrays.asList(rule.groups);
                    int date = columns.indexOf("date"), time = columns.indexOf("time");
                    if (date >= 0 && time >= 0) {
                        res.happenedAt = bankEventTime(m.group(date + 1) + " " + m.group(time + 1), true);
                        res.hasTime = res.happenedAt > 0;
                    }
                }
                if ("cib-arabic".equals(res.patternId)) {
                    boolean debitLeg = "out".equals(res.direction) && "transfer".equals(res.kind)
                            && CIB_UNNAMED_DESTINATION.matcher(text).find();
                    if (debitLeg) res.kind = "cib_settlement_debit";
                    else if ("card_payment".equals(res.kind)) res.kind = "cib_settlement_credit";
                    if (debitLeg || "cib_settlement_credit".equals(res.kind)) {
                        int date = java.util.Arrays.asList(rule.groups).indexOf("date");
                        if (date >= 0) res.happenedAt = bankEventTime(m.group(date + 1), false);
                        res.hasTime = false;
                        if (res.happenedAt <= 0) continue;
                    }
                }
                if ("account".equals(rule.direction)) {
                    res.direction = directionFromAccount(text);
                }
                if ("arab-bank".equals(res.patternId) && "transfer".equals(res.kind)) {
                    res.kind = "in".equals(res.direction) ? "instant_transfer_credit" : "instant_transfer_debit";
                    if ("in".equals(res.direction)) res.category = "دخل آخر";
                }
                if ("in".equals(res.direction) && "راتب".equals(res.category)
                        && Pattern.compile("(?:^|[^\\p{L}])راتب(?:$|[^\\p{L}])").matcher(text).find()) {
                    res.kind = "salary";
                }
                if ("arab-bank".equals(res.patternId) && "salary".equals(res.kind)) {
                    int date = java.util.Arrays.asList(rule.groups).indexOf("date");
                    if (date >= 0) res.happenedAt = bankEventTime(m.group(date + 1), false);
                }
                if (res.kind.startsWith("instant_transfer_") || "cib_debit_purchase".equals(res.kind)) {
                    res.method = "إنستاباي";
                }
                if ("cib_card_statement".equals(res.kind)) {
                    res.statement = BankCardStatement.parse(statementPeriod, statementDay, res.amountCents, statementMinimum);
                    if (res.statement != null) return res;
                    continue;
                }
                if (res.amountCents <= 0 || ((res.kind.startsWith("instant_transfer_") || "cib_debit_purchase".equals(res.kind) || "cib_atm_withdrawal".equals(res.kind))
                        && res.happenedAt <= 0)) {
                    continue;
                }
                if (rule.category.length() == 0 && res.subcategory.length() == 0
                        && !res.needsCategory) {
                    res.category = categoryFor(("cib-credit-card".equals(res.patternId) || "cib_debit_purchase".equals(res.kind))
                            ? res.merchant : text,
                            defaultCategory);
                }
                return res;
            }
        }
        return null;
    }

    /** A hotline number in the text names the bank even when nothing else does. */
    private List<BankPattern> orderedByHotline(String text) {
        List<BankPattern> first = new ArrayList<BankPattern>();
        for (int i = 0; i < hotlines.size(); i++) {
            String[] h = hotlines.get(i);
            if (h[0].length() == 0 || !text.contains(h[0])) {
                continue;
            }
            for (int k = 0; k < bankPatterns.size(); k++) {
                BankPattern pat = bankPatterns.get(k);
                if (pat.id.equals(h[1]) && !first.contains(pat)) {
                    first.add(pat);
                }
            }
        }
        for (int i = 0; i < bankPatterns.size(); i++) {
            if (!first.contains(bankPatterns.get(i))) {
                first.add(bankPatterns.get(i));
            }
        }
        return first;
    }

    /**
     * Direction comes from the phrase that names the account, never the verb: the same verb
     * ("تم تنفيذ تحويل لحظي") introduces both an outgoing and an incoming message.
     */
    private static String directionFromAccount(String text) {
        if (ACC_OUT.matcher(text).find()) {
            return "out";
        }
        if (ACC_IN.matcher(text).find()) {
            return "in";
        }
        return "out";
    }

    private static final Pattern ACC_OUT =
            Pattern.compile("من\\s*حسابك|من\\s*حساب\\s*[*0-9]");
    private static final Pattern ACC_IN =
            Pattern.compile("(?:الى|إلى)\\s*حسابك|لحسابك|لحساب\\s*[*0-9]");

    /**
     * A run of masks: two or more of X, * or a bullet, a single one that opens a word and is
     * followed by a digit (banks write the account that way), or three or more dots. Two dots in
     * ordinary prose are not a mask.
     */
    private static final Pattern MASK_RUN = Pattern.compile(
            "(?:[Xx*\u2022]{2,}|(?<![A-Za-z0-9])[Xx*\u2022](?=[0-9])|\\.{3,})");

    /** The digits that follow a mask: three or four of them, and nothing after a fifth. */
    private static final Pattern MASK_TAIL =
            Pattern.compile("^\\s*[-\u2013\u2014]?\\s*([0-9]{3,4})(?![0-9])");

    /**
     * 733*9025, ********6621 and ending with#5071 all reduce to the last four digits.
     *
     * When the value carries a mask, the mask decides: the digits after the LAST mask run, and
     * only when there are exactly four. "101XX58XXX01" has two digits after its last mask, so the
     * answer is that we do not know the account, not a guess that could match the wrong one. A
     * mask followed by three digits means the first of the four is itself masked: "XXX675" is
     * "X675", which is how the card is shown on screen.
     */
    static String last4(String value) {
        String v = value == null ? "" : value.trim();
        Matcher mask = MASK_RUN.matcher(v);
        int lastEnd = -1;
        while (mask.find()) {
            lastEnd = mask.end();
        }
        if (lastEnd >= 0) {
            Matcher tail = MASK_TAIL.matcher(v.substring(lastEnd));
            if (tail.find()) {
                String d = tail.group(1);
                return d.length() == 4 ? d : "X" + d;
            }
            return "";
        }
        Matcher m = Pattern.compile("([0-9]{4,16})\\s*$").matcher(v);
        if (m.find()) {
            String d = m.group(1);
            return d.length() > 4 ? d.substring(d.length() - 4) : d;
        }
        return v.replace("*", "").trim();
    }

    /** "WE-FBB-Pre" is a biller code: split on the hyphen and match the first token. */
    private String[] matchBiller(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.length() == 0) {
            return null;
        }
        String token = v;
        if (v.indexOf('-') > 0 && v.indexOf(' ') < 0) {
            token = v.substring(0, v.indexOf('-'));
        }
        for (int i = 0; i < billers.size(); i++) {
            String[] b = billers.get(i);
            if (b[0] != null && b[0].length() > 0 && b[0].equalsIgnoreCase(token.trim())) {
                return b;
            }
        }
        return null;
    }

    private String[] matchAggregator(String raw) {
        String v = raw == null ? "" : raw.trim().toLowerCase();
        for (int i = 0; i < aggregators.size(); i++) {
            String[] a = aggregators.get(i);
            if (a[0].length() > 0 && v.startsWith(a[0].toLowerCase())) {
                return a;
            }
        }
        return null;
    }

    /** Hyphens are only a separator when the first token is a known biller or aggregator. */
    private String[] matchKnownMerchant(String raw) {
        String canon = canonical(raw);
        if (canon.length() == 0) {
            return null;
        }
        for (int i = 0; i < merchants.size(); i++) {
            String[] m = merchants.get(i);
            if (m[0].length() > 0 && canon.startsWith(m[0].toLowerCase())) {
                return m;
            }
        }
        return null;
    }

    private static String canonical(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        String low = raw.toLowerCase();
        for (int i = 0; i < low.length(); i++) {
            char c = low.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String trimTrailing(String value) {
        String v = value.trim();
        while (v.length() > 0) {
            char c = v.charAt(v.length() - 1);
            if (Character.isDigit(c)) {
                break;
            }
            v = v.substring(0, v.length() - 1);
        }
        return v;
    }

    /**
     * "XZQWV testshop" is a code plus a word: the code is not a name, so the word is the merchant.
     * Anything already readable is left alone.
     */
    private static String normaliseMerchant(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.length() == 0) {
            return v;
        }
        String[] parts = v.split("\\s+");
        if (parts.length > 1) {
            String first = parts[0];
            boolean allCaps = true;
            for (int i = 0; i < first.length(); i++) {
                char c = first.charAt(i);
                if (Character.isLetter(c) && !Character.isUpperCase(c)) {
                    allCaps = false;
                    break;
                }
            }
            if (allCaps && first.length() >= 3) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < parts.length; i++) {
                    if (sb.length() > 0) {
                        sb.append(' ');
                    }
                    sb.append(parts[i]);
                }
                String rest = sb.toString().trim();
                if (rest.length() > 0) {
                    return rest;
                }
            }
        }
        return v;
    }

    /** "14 OCT 2026": a day, an English month name and a year. */
    private static final Pattern CIB_UNNAMED_DESTINATION = Pattern.compile(
            "\\bwith\\s+transfer\\s+to\\s+another\\s+account\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MONTH_DATE =
            Pattern.compile("([0-9]{1,2})\\s+([A-Za-z]{3,9})\\s+([0-9]{2,4})");
    private static final String[] MONTHS = {"jan", "feb", "mar", "apr", "may", "jun",
            "jul", "aug", "sep", "oct", "nov", "dec"};

    private static int monthNumber(String name) {
        String low = name.toLowerCase();
        for (int i = 0; i < MONTHS.length; i++) {
            if (low.startsWith(MONTHS[i])) {
                return i;
            }
        }
        return -1;
    }

    static long bankEventTime(String raw, boolean time) {
        String value = raw.trim().replaceAll("\\s+", " ").replace('-', '/').replace('.', '/');
        Matcher named = MONTH_DATE.matcher(value);
        if (!time && named.matches()) {
            int month = monthNumber(named.group(2));
            if (month < 0) return 0L;
            value = named.group(1) + "/" + (month + 1) + "/" + named.group(3);
        }
        String[] split = value.split("[ /]");
        if (split.length >= 3 && split[2].length() == 2) {
            value = split[0] + "/" + split[1] + "/20" + split[2]
                    + (time && split.length == 4 ? " " + split[3] : "");
        }
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                time ? "dd/MM/yyyy HH:mm" : "dd/MM/yyyy", java.util.Locale.US);
        fmt.setTimeZone(java.util.TimeZone.getTimeZone("Africa/Cairo"));
        fmt.setLenient(false);
        java.text.ParsePosition position = new java.text.ParsePosition(0);
        java.util.Date parsed = fmt.parse(value, position);
        return parsed == null || position.getIndex() != value.length() ? 0L : parsed.getTime();
    }

    /** Builds the event time out of the message's own date and time. */
    private static long mergeDate(long current, String name, String value) {
        try {
            java.util.Calendar c = java.util.Calendar.getInstance();
            if (current > 0) {
                c.setTimeInMillis(current);
            }
            if ("date".equals(name)) {
                Matcher named = MONTH_DATE.matcher(value.trim());
                if (named.matches()) {
                    int year = Integer.parseInt(named.group(3));
                    if (year < 100) {
                        year += 2000;
                    }
                    int month = monthNumber(named.group(2));
                    if (month < 0) return current;
                    c.set(year, month, Integer.parseInt(named.group(1)));
                    c.set(java.util.Calendar.HOUR_OF_DAY, 0);
                    c.set(java.util.Calendar.MINUTE, 0);
                    c.set(java.util.Calendar.SECOND, 0);
                    c.set(java.util.Calendar.MILLISECOND, 0);
                    return c.getTimeInMillis();
                }
                String[] parts = value.split("[-/.]");
                int year = Integer.parseInt(parts[2]);
                if (year < 100) {
                    year += 2000;
                }
                c.set(year, Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[0]));
            } else {
                String[] parts = value.split(":");
                c.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(parts[0]));
                c.set(java.util.Calendar.MINUTE, Integer.parseInt(parts[1]));
            }
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return current;
        }
    }

    private Sender matchSender(String address) {
        if (address == null) {
            return null;
        }
        String a = normalizeAddress(address);
        if (a.length() == 0) {
            return null;
        }
        for (int i = 0; i < senders.size(); i++) {
            Sender s = senders.get(i);
            for (int k = 0; k < s.addresses.size(); k++) {
                String cand = s.addresses.get(k);
                if (cand.length() >= 3 && (a.equals(cand) || a.contains(cand) || cand.contains(a))) {
                    return s;
                }
            }
        }
        return null;
    }

    private static String normalizeAddress(String s) {
        StringBuilder sb = new StringBuilder();
        String low = s.toLowerCase();
        for (int i = 0; i < low.length(); i++) {
            char c = low.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String normalizeDigits(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                sb.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                sb.append((char) ('0' + (c - '\u06F0')));
            } else if (c == '\u066B') {
                sb.append('.');
            } else if (c == '\u066C') {
                sb.append(',');
            } else if (c == '\u00A0') {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String cleanMerchant(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        while (s.length() > 0) {
            char c = s.charAt(s.length() - 1);
            if (c == '.' || c == ',' || c == ':' || c == '-' || c == '*' || c == ' ') {
                s = s.substring(0, s.length() - 1).trim();
            } else {
                break;
            }
        }
        if (s.length() > 40) {
            s = s.substring(0, 40).trim();
        }
        return s;
    }

    private static boolean isNumeric(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isDigit(c) && c != '.' && c != ',' && c != ' ') {
                return false;
            }
        }
        return s.length() > 0;
    }
}
