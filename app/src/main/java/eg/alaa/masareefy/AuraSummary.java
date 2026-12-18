package eg.alaa.masareefy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The whole assistant integration: a compact plain-text summary of the month that he can hand to
 * the assistant from WhatsApp, and one cached line for the home card. No network anywhere.
 */
public final class AuraSummary {

    private AuraSummary() {
    }

    private static long monthStart() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_MONTH, 1);
        Plans.zeroTime(c);
        return c.getTimeInMillis();
    }

    private static String monthName() {
        String[] names = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو",
                "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
        return names[Calendar.getInstance().get(Calendar.MONTH)];
    }

    /** Plain text, Arabic, one block he can send as-is. */
    public static String monthText(Context ctx, ExpenseDb db) {
        long since = monthStart();
        long out = db.sumSince(since, "out");
        long in = db.sumSince(since, "in");
        StringBuilder sb = new StringBuilder();
        sb.append("دي مصاريف شهر ").append(monthName()).append(":\n");
        sb.append("\u200F• إجمالي المصروف: ").append(Fmt.money(out)).append(" ج.م\n");
        if (in > 0) {
            sb.append("\u200F• الدخل: ").append(Fmt.money(in)).append(" ج.م\n");
        }
        List<String[]> top = db.topCategories(since, 5);
        if (!top.isEmpty()) {
            sb.append("\u200F• أكبر الفئات: ");
            for (int i = 0; i < top.size(); i++) {
                if (i > 0) {
                    sb.append("، ");
                }
                sb.append(top.get(i)[0]).append(" ").append(Fmt.money(Long.parseLong(top.get(i)[1])));
            }
            sb.append("\n");
        }
        long monthBudget = db.monthlyBudget();
        LinkedHashMap<String, Long> caps = db.categoryBudgets();
        if (monthBudget > 0 || !caps.isEmpty()) {
            sb.append("\u200F• الميزانيات: ");
            boolean first = true;
            if (monthBudget > 0) {
                sb.append("الشهر ").append(Fmt.money(out)).append("/").append(Fmt.money(monthBudget));
                first = false;
            }
            for (Map.Entry<String, Long> e : caps.entrySet()) {
                if (!first) {
                    sb.append("، ");
                }
                first = false;
                sb.append(e.getKey()).append(" ")
                        .append(Fmt.money(db.spentCategory(e.getKey(), since)))
                        .append("/").append(Fmt.money(e.getValue().longValue()));
            }
            sb.append("\n");
        }
        List<Goal> goals = db.goals();
        if (!goals.isEmpty()) {
            sb.append("\u200F• الأهداف: ");
            for (int i = 0; i < goals.size(); i++) {
                Goal g = goals.get(i);
                if (i > 0) {
                    sb.append("، ");
                }
                sb.append(g.name).append(" ").append(Fmt.money(g.savedCents))
                        .append("/").append(Fmt.money(g.targetCents));
            }
            sb.append("\n");
        }
        long[] split = db.essentialSplit(since);
        long splitTotal = split[0] + split[1];
        if (splitTotal > 0) {
            sb.append("\u200F• أساسي ").append(Fmt.digits(String.valueOf(Math.round(split[0] * 100.0 / splitTotal)))).append("%")
                    .append(" وكمالي ").append(Fmt.digits(String.valueOf(Math.round(split[1] * 100.0 / splitTotal)))).append("%\n");
        }
        sb.append("\nقولّي إيه أكتر حاجة أقدر أوفرها الشهر الجاي.");
        return sb.toString();
    }

    /**
     * The home card: the single most notable thing about the month, computed on the device and
     * cached so it renders with no network at all.
     */
    public static String homeLine(ExpenseDb db) {
        long since = monthStart();
        long out = db.sumSince(since, "out");
        LinkedHashMap<String, Long> caps = db.categoryBudgets();
        for (Map.Entry<String, Long> e : caps.entrySet()) {
            long spent = db.spentCategory(e.getKey(), since);
            long cap = e.getValue().longValue();
            if (cap > 0 && spent > cap) {
                return "تعديت ميزانية " + e.getKey() + " بـ " + Fmt.money(spent - cap) + " ج.م";
            }
        }
        long monthBudget = db.monthlyBudget();
        if (monthBudget > 0 && out > 0) {
            int pct = (int) Math.round(out * 100.0 / monthBudget);
            return "صرفت " + Fmt.digits(String.valueOf(pct)) + "% من ميزانية الشهر";
        }
        List<String[]> top = db.topCategories(since, 1);
        if (top.isEmpty() || out <= 0) {
            return "لسه مفيش مصاريف الشهر ده — سجل أول مصروف وهحسبلك الصورة.";
        }
        long topCents = Long.parseLong(top.get(0)[1]);
        int share = (int) Math.round(topCents * 100.0 / out);
        return "أكبر بند: " + top.get(0)[0] + " " + Fmt.money(topCents) + " ج.م";
    }

    /** Recompute and keep the line, so the card shows even before anything else loads. */
    public static String cachedLine(Context ctx, ExpenseDb db) {
        SharedPreferences p = ctx.getSharedPreferences("masrofi", Context.MODE_PRIVATE);
        String line;
        try {
            line = homeLine(db);
        } catch (Exception e) {
            line = p.getString("aura_line", "");
        }
        if (line != null && line.length() > 0) {
            p.edit().putString("aura_line", line).apply();
        }
        return line == null ? "" : line;
    }
}
