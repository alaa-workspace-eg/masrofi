package eg.alaa.masareefy;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

/**
 * A second pair of eyes on the numbers.
 *
 * Everything else in this app computes a total once, with the app's own helpers, and a mistake in
 * one of them is invisible because nothing else checks it. This class walks the same rows a
 * different way: it opens the database read-only, reads every movement as a row, and applies the
 * written rules itself, in its own arithmetic, sharing no query and no helper with the app.
 *
 * When the two agree, the figure is confirmed by two independent paths. When they disagree, the
 * written rule decides which one is right. When there is no written rule for the difference, the
 * answer is «مش عارف» — never a guess, and never quietly picking one of the two.
 */
public final class Audit {

    /** One figure, computed twice. */
    public static final class Figure {
        public final String name;
        public final long app;
        public final long audit;
        /** The written rule that settles a disagreement, or empty when none has been written. */
        public final String rule;

        Figure(String name, long app, long audit, String rule) {
            this.name = name;
            this.app = app;
            this.audit = audit;
            this.rule = rule;
        }

        public boolean agree() {
            return app == audit;
        }

        public boolean ruleDecides() {
            return !agree() && rule.length() > 0;
        }

        public boolean unknown() {
            return !agree() && rule.length() == 0;
        }

        /** What the audit says about this figure, in the words the screen shows. */
        public String verdict() {
            if (agree()) {
                return "مطابق";
            }
            return ruleDecides() ? "القاعدة تحكم" : "مش عارف";
        }
    }

    /**
     * The written rules. Each one is a sentence the app already lives by, and each is applied
     * here on its own terms rather than by reusing the app's filters.
     */
    private static final String RULE_TRANSFER = "التحويل بين حساباتك مش مصروف";
    private static final String RULE_CARD_PAYMENT = "سداد البطاقة مش مصروف: الشراء نفسه اتسجل";
    private static final String RULE_REFUND = "الاسترداد بيقلل المصروف";
    private static final String RULE_LOAN = "قرض مش دخل";

    private Audit() {
    }

    /** Both figures for one window: what the app says, and what a separate pass says. */
    public static List<Figure> run(Context ctx, long from, long to) {
        List<Figure> out = new ArrayList<Figure>();
        long[] mine = recount(ctx, from, to);
        ExpenseDb db = new ExpenseDb(ctx);
        try {
            out.add(new Figure("المصروف", db.sumBetween(from, to, "out"), mine[0], RULE_TRANSFER));
            out.add(new Figure("الدخل", db.sumBetween(from, to, "in"), mine[1], RULE_LOAN));
        } finally {
            db.close();
        }
        return out;
    }

    /** {spend, income} computed from the rows themselves. */
    static long[] recount(Context ctx, long from, long to) {
        long spend = 0L;
        long income = 0L;
        SQLiteDatabase raw = null;
        Cursor c = null;
        try {
            raw = SQLiteDatabase.openDatabase(ctx.getDatabasePath("masareefy.db").getPath(),
                    null, SQLiteDatabase.OPEN_READONLY);
            c = raw.rawQuery("SELECT direction, amount_cents, kind, internal, is_transfer, created_at"
                    + " FROM expenses", null);
            int dir = c.getColumnIndex("direction");
            int amount = c.getColumnIndex("amount_cents");
            int kind = c.getColumnIndex("kind");
            int internal = c.getColumnIndex("internal");
            int transfer = c.getColumnIndex("is_transfer");
            int created = c.getColumnIndex("created_at");
            while (c.moveToNext()) {
                long at = created < 0 ? 0L : c.getLong(created);
                if (at < from || at > to) {
                    continue;
                }
                String direction = dir < 0 || c.isNull(dir) ? "out" : c.getString(dir);
                String k = kind < 0 || c.isNull(kind) ? "" : c.getString(kind);
                boolean own = (internal >= 0 && !c.isNull(internal) && c.getInt(internal) != 0)
                        || (transfer >= 0 && !c.isNull(transfer) && c.getInt(transfer) != 0);
                long cents = amount < 0 || c.isNull(amount) ? 0L : c.getLong(amount);
                if ("transfer".equals(k) || "card_payment".equals(k) || own) {
                    continue;                                   // RULE_TRANSFER, RULE_CARD_PAYMENT
                }
                if ("loan_proceeds".equals(k)) {
                    continue;                                   // RULE_LOAN
                }
                if ("refund".equals(k)) {
                    spend -= cents;                             // RULE_REFUND
                    continue;
                }
                if ("in".equals(direction)) {
                    income += cents;
                } else {
                    spend += cents;
                }
            }
        } catch (Exception e) {
            return new long[]{0L, 0L};
        } finally {
            if (c != null) {
                c.close();
            }
            if (raw != null) {
                raw.close();
            }
        }
        return new long[]{spend, income};
    }
}
