package eg.alaa.masareefy;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Monthly report, rendered entirely on the device in the app's Cairo typeface. */
public final class MonthReport {
    public static final int PAGE_W = 595, PAGE_H = 842;
    private static final int M = 38, W = PAGE_W - 2 * M, END = 775;
    private static final int INK = 0xff2a211b, MUTED = 0xff6d5c4d, LINE = 0xffeadfd2;
    private static final int ACCENT = 0xffa4481e, WARM = 0xfffff6ec;
    private static final int PALE = 0xfff7f8f2;
    private static final Locale AR = new Locale("ar", "EG");

    private MonthReport() {}

    public static File build(Context ctx, ExpenseDb db, Calendar month) throws IOException {
        return build(ctx, db, month, Calendar.getInstance(month.getTimeZone()), false);
    }

    static File build(Context ctx, ExpenseDb db, Calendar month, Calendar snapshot, boolean demo)
            throws IOException {
        Calendar from = firstOf(month);
        Calendar to = (Calendar) from.clone();
        to.add(Calendar.MONTH, 1);
        Calendar prev = (Calendar) from.clone();
        prev.add(Calendar.MONTH, -1);
        return buildRange(ctx, db, from, to, prev, snapshot, true, demo);
    }

    static File scheduled(Context ctx, ExpenseDb db, ReportSchedule.Due due) throws IOException {
        ReportSchedule.Period period = ReportSchedule.period(db, due);
        return buildRange(ctx, db, period.start, period.end, period.previous,
                Calendar.getInstance(period.start.getTimeZone()), period.calendarMonth, false);
    }

    private static File buildRange(Context ctx, ExpenseDb db, Calendar from, Calendar to,
                                   Calendar prev, Calendar snapshot, boolean monthly, boolean demo) throws IOException {
        Set<String> essential = db.essentialCategories();
        long through = Math.min(to.getTimeInMillis() - 1, snapshot.getTimeInMillis());
        Period now = new Period(db.expensesBetween(from.getTimeInMillis(), through),
                essential, from);
        Period old = new Period(db.expensesBetween(prev.getTimeInMillis(), from.getTimeInMillis() - 1),
                essential, prev);
        File dir = new File(ctx.getCacheDir(), "reports");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create reports folder");
        Calendar last = (Calendar) to.clone();
        last.add(Calendar.DATE, -1);
        String stem = monthly ? format(from, "yyyy-MM", Locale.US)
                : Payday.key(from) + "_" + Payday.key(last);
        File out = demo ? new File(dir, "masareefy-demo-" + stem + ".pdf")
                : File.createTempFile("masareefy-" + stem + "-", ".pdf", dir);
        PdfDocument doc = new PdfDocument();
        Writer w = new Writer(ctx, doc, from, last, monthly, demo);
        try {
            summary(w, now, old, prev, db, snapshot);
            spend(w, now, old);
            obligations(w, db, snapshot);
            cards(w, db, snapshot);
            goals(w, db, now, snapshot);
            appendix(w, now);
            w.finish();
            try (FileOutputStream stream = new FileOutputStream(out)) {
                doc.writeTo(stream);
            }
            return out;
        } finally {
            w.finish();
            doc.close();
        }
    }

    private static void summary(Writer w, Period now, Period old, Calendar prev, ExpenseDb db,
                                Calendar snapshot) {
        w.page(w.monthly ? "ملخص الشهر" : "ملخص الفترة", "الدخل والمصروف والصافي بالجنيه المصري");
        w.tiles(new String[]{"الدخل", "المصروف", "الصافي"},
                new String[]{money(now.in), money(now.out), money(now.net())});
        w.section(w.monthly ? "مقارنة بالشهر اللي فات" : "مقارنة بالفترة اللي فاتت");
        String[] head = {"البند", w.monthly ? date(w.month, "MMMM") : "الفترة دي",
                w.monthly ? date(prev, "MMMM") : "الفترة السابقة", "الفرق"};
        int[] widths = {167, 117, 117, 118};
        w.tableHead(head, widths);
        w.cells(widths, false, "الدخل", money(now.in), money(old.in), delta(now.in - old.in));
        w.cells(widths, false, "المصروف", money(now.out), money(old.out), delta(now.out - old.out));
        w.cells(widths, false, "الصافي", money(now.net()), money(old.net()), delta(now.net() - old.net()));
        w.cells(widths, false, "نسبة التوفير", pct(now.net(), now.in), pct(old.net(), old.in),
                Fmt.hideAmounts ? "•••" : now.in > 0 && old.in > 0 ? "\u2066" + digit(Math.round(100.0 * now.net() / now.in
                        - 100.0 * old.net() / old.in)) + "\u2069 نقطة" : "غير محسوبة");
        if (old.rows.isEmpty()) w.note("مفيش حركات مسجّلة في الفترة السابقة للمقارنة.");
        w.section(w.monthly ? "الشهر بالأرقام" : "الفترة بالأرقام");
        Calendar biggest = (Calendar) w.month.clone();
        long max = 0;
        for (Map.Entry<Long, Long> e : now.days.entrySet()) {
            if (e.getValue() > max) { max = e.getValue(); biggest.setTimeInMillis(e.getKey()); }
        }
        w.pair("أكبر يوم صرف", max > 0 ? date(biggest, "d MMMM") + " · " + money(max) : "مفيش مصاريف");
        w.pair("متوسط المصروف على أيام الفترة", money(Math.round(now.out / (double) elapsed(w.month, w.last, snapshot))));
        w.pair("الحركات المسجّلة", digit(now.rows.size()));
        w.pair("منها تحويلات وحركات داخلية", digit(now.transfers));
        w.note("نسبة التوفير = الصافي ÷ الدخل. التحويلات والحركات الداخلية ظاهرة في الملحق بس مش داخلة في الإجماليات.");
        int pending = db.pendingList().size();
        if (pending > 0) w.warning("فيه " + digit(pending) + " دفعات مستنية تأكيد وقت التصدير. مش داخلة في التقرير.");
        w.section("صحتك المالية");
        long fund = 0, monthly = 0;
        for (Goal g : db.goals()) if ("صندوق الطوارئ".equals(g.name)) { fund = g.savedCents; break; }
        for (Installment in : db.allInstallments()) {
            if (in.active && in.paidThrough < in.payments) monthly += Cards.monthly(in);
        }
        if (!w.monthly) w.note("درجة الصحة المالية بتظهر في التقرير الشهري عشان ما تتقارنش بفترة أقصر.");
        else if (now.in <= 0) w.note("مفيش دخل مسجّل يسمح بحساب الدرجة.");
        else {
            Health.Result h = Health.score(now.in, now.out, now.essential, monthly, fund, now.essential);
            w.pair(w.monthly ? "درجة الشهر" : "درجة الفترة", Fmt.hideAmounts ? "•••" : digit(h.score) + " من ١٠٠");
            w.note("الدرجة من التوفير والمصروف الأساسي خلال الفترة، ومن الأقساط والطوارئ بتاريخ "
                    + date(snapshot, "d MMMM yyyy") + ".");
        }
    }

    private static void spend(Writer w, Period now, Period old) {
        w.page("المصروف راح فين؟", "الأساسي والكمالي، والفئات، وأكبر الجهات أو الأوصاف المسجّلة");
        long gross = now.out + now.refunds;
        if (now.refunds > 0) w.note("تفصيل الفئات قبل خصم المرتجعات. إجمالي المرتجعات " + money(now.refunds) + " ج.م.");
        w.tiles(new String[]{"أساسي", "كمالي"}, new String[]{money(now.essential), money(gross - now.essential)});
        w.bar(now.essential, gross);
        w.note("الأساسي " + pct(now.essential, gross) + " · الكمالي "
                + pct(gross - now.essential, gross) + " · الفئات من غير تصنيف أساسي بتدخل في الكمالي.");
        w.section("الصرف حسب الفئة");
        int[] widths = {158, 109, 78, 92, 82};
        String[] heads = {"الفئة", "المبلغ", "النسبة", w.monthly ? "فرق الشهر" : "فرق الفترة", "حركات"};
        w.tableHead(heads, widths);
        for (Map.Entry<String, Long> e : ranked(now.cats)) {
            w.room(62, "المصروف حسب الفئة", "تابع الفئات");
            w.repeatHead(heads, widths);
            String k = e.getKey(); long v = e.getValue();
            w.cells(widths, false, k, money(v), pct(v, gross), delta(v - value(old.cats, k)), digit(value(now.counts, k)));
        }
        if (now.cats.isEmpty()) w.note("مفيش مصروفات مسجّلة.");
        w.room(155, "المصروف حسب التاجر", "أكبر الجهات أو الأوصاف في حركات المصروف");
        w.section("أكبر التجار أو الأوصاف المسجّلة");
        List<Map.Entry<String, Long>> top = ranked(now.merchants);
        for (int i = 0; i < Math.min(5, top.size()); i++) {
            w.room(43, "المصروف حسب التاجر", "تابع أكبر الجهات أو الأوصاف");
            w.pair(top.get(i).getKey(), money(top.get(i).getValue()));
        }
        if (top.isEmpty()) w.note("مفيش أسماء أو أوصاف مسجّلة مع المصروفات.");
    }

    private static void obligations(Writer w, ExpenseDb db, Calendar snapshot) {
        w.page("مصروفات الموسم والأقساط", "الالتزامات المسجّلة لحد " + date(snapshot, "d MMMM yyyy"));
        w.section("مصروفات الموسم");
        List<ExpenseDb.Seasonal> all = db.seasonalItems();
        long year = 0;
        for (ExpenseDb.Seasonal s : all) year += s.amountCents;
        w.tiles(new String[]{"إجمالي السنة", "المبلغ لو اتوزع على كل شهر"},
                new String[]{money(year), money(Math.round(year / 12.0))});
        int[] season = {278, 117, 124};
        String[] sh = {"البند", "شهر الدفع", "المبلغ"};
        w.tableHead(sh, season);
        for (ExpenseDb.Seasonal s : all) {
            w.room(62, "مصروفات الموسم", "تابع البنود السنوية");
            w.repeatHead(sh, season);
            Calendar m = firstOf(w.month); m.set(Calendar.MONTH, s.month - 1);
            w.cells(season, false, s.name, date(m, "MMMM"), money(s.amountCents));
        }
        if (all.isEmpty()) w.note("مفيش بنود موسمية مسجّلة.");
        w.room(145, "الأقساط الجارية", "الالتزامات المسجّلة لحد " + date(snapshot, "d MMMM yyyy"));
        w.section("الأقساط الجارية");
        long monthly = 0, remaining = 0;
        int count = 0;
        for (Installment in : db.allInstallments()) {
            int left = Math.max(0, in.payments - Math.max(0, in.paidThrough));
            if (!in.active || left == 0) continue;
            count++;
            long due = left == 1 ? Cards.lastPayment(in) : Cards.monthly(in);
            long rest = Math.max(0, in.totalCents - Cards.monthly(in) * (in.payments - left));
            monthly += due; remaining += rest;
            Calendar d = (Calendar) snapshot.clone(); d.setTimeInMillis(in.firstDueAt);
            d.add(Calendar.MONTH, in.payments - left);
            w.room(77, "الأقساط الجارية", "تابع الأقساط");
            w.pair(in.name, money(due));
            w.note("فاضل " + digit(left) + " دفعات · المتبقي " + money(rest)
                    + " · ميعاد أول دفعة لسه مش مسجّلة: " + (in.firstDueAt > 0 ? date(d, "d MMMM yyyy") : "مش مسجّل"));
        }
        if (count == 0) w.note("مفيش أقساط جارية.");
        else {
            w.room(100, "الأقساط الجارية", "إجمالي الأقساط");
            w.tiles(new String[]{"إجمالي الدفعات الجاية", "إجمالي المتبقي"}, new String[]{money(monthly), money(remaining)});
        }
    }

    private static void cards(Writer w, ExpenseDb db, Calendar snapshot) {
        w.page("الكروت ودورة الكشف", "لقطة بتاريخ " + date(snapshot, "d MMMM yyyy") + " · حسب الحركات المسجّلة في التطبيق");
        List<Card> cards = db.cards();
        if (cards.isEmpty()) w.note("مفيش كروت مسجّلة.");
        for (Card k : cards) {
            w.room(370, "الكروت ودورة الكشف", "تابع الكروت · " + date(snapshot, "d MMMM yyyy"));
            w.section(k.name);
            Account a = k.accountId > 0 ? db.account(k.accountId) : null;
            boolean linked = a != null && a.isCredit();
            long used = linked ? Math.max(0, -a.balanceCents) : 0;
            w.tiles(new String[]{"حد الكارت", "المستخدم حسب رصيد الحساب"}, new String[]{
                    k.limitCents > 0 ? money(k.limitCents) : "مش مسجّل",
                    linked ? money(used) : "الحساب مش مربوط"});
            if (linked && k.limitCents > 0) {
                w.bar(used, k.limitCents);
                w.pair("نسبة استخدام الحد", pct(used, k.limitCents));
            }
            Calendar closed = closing(k, snapshot);
            Calendar openEnd = firstOf(closed); openEnd.add(Calendar.MONTH, 1);
            openEnd.set(Calendar.DAY_OF_MONTH, Cards.clampDay(k.closingDay, openEnd));
            Calendar closedEnd = startDay(closed); closedEnd.add(Calendar.DATE, 1);
            Calendar due = paymentDay(k, closed), nextDue = paymentDay(k, openEnd);
            w.section("المقفول والقادم");
            w.pair("الكشف المقفول", date(opening(k, closed), "d MMMM") + " لحد " + date(closed, "d MMMM"));
            w.pair("الدورة المفتوحة", date(opening(k, openEnd), "d MMMM") + " لحد " + date(openEnd, "d MMMM"));
            if (linked && a.mask != null && !a.mask.isEmpty()) {
                long closedSpend = purchases(db, a.mask, opening(k, closed), closedEnd);
                Calendar through = (Calendar) snapshot.clone(); through.add(Calendar.MILLISECOND, 1);
                long nextSpend = purchases(db, a.mask, opening(k, openEnd), through);
                long paid = payments(db, k.id, closedEnd, snapshot);
                w.pair("مشتريات الكشف المقفول", money(closedSpend));
                w.pair("سداد مسجّل من بعد الإغلاق", money(paid));
                w.pair("ميعاد سداد الكشف المقفول", date(due, "d MMMM yyyy"));
                w.pair("مشتريات الدورة المفتوحة لحد يوم التقرير", money(nextSpend));
                w.pair("ميعاد سداد الكشف القادم", date(nextDue, "d MMMM yyyy"));
                w.note("دي مشتريات مسجّلة، مش قيمة الاستحقاق البنكي. الأقساط والفوايد والرسوم ممكن تغيّر المبلغ في كشف البنك.");
            } else {
                w.pair("ميعاد سداد الكشف المقفول", date(due, "d MMMM yyyy"));
                w.pair("ميعاد سداد الكشف القادم", date(nextDue, "d MMMM yyyy"));
                w.note("مشتريات الكشف مش محسوبة لأن الكارت مش مربوط بحساب له رقم مطابق.");
            }
        }
    }

    private static long purchases(ExpenseDb db, String mask, Calendar start, Calendar end) {
        if (!start.before(end)) return 0;
        long result = 0;
        for (Expense e : db.expensesBetween(start.getTimeInMillis(), end.getTimeInMillis() - 1)) {
            if (mask.equals(e.accountMask) && !transfer(e) && !"in".equals(e.direction)
                    && !"installment".equals(e.source)) result += e.amountCents;
        }
        return result;
    }

    private static long payments(ExpenseDb db, long id, Calendar start, Calendar end) {
        try (Cursor c = db.getReadableDatabase().rawQuery("SELECT COALESCE(SUM(amount_cents),0) "
                + "FROM card_payments WHERE card_id=? AND paid_at>=? AND paid_at<=?",
                new String[]{Long.toString(id), Long.toString(start.getTimeInMillis()), Long.toString(end.getTimeInMillis())})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    private static void goals(Writer w, ExpenseDb db, Period now, Calendar snapshot) {
        w.page("الأهداف وصندوق الطوارئ", "الأرصدة المسجّلة بتاريخ " + date(snapshot, "d MMMM yyyy"));
        List<Goal> all = db.goals();
        Goal fund = null;
        for (Goal g : all) if ("صندوق الطوارئ".equals(g.name)) { fund = g; break; }
        w.section("صندوق الطوارئ");
        if (fund == null) w.note("مفيش صندوق طوارئ مسجّل.");
        else {
            goal(w, fund);
            w.pair("تغطية المصروف الأساسي", w.monthly && now.essential > 0
                    ? (Fmt.hideAmounts ? "•••" : Fmt.digits(String.format(Locale.US, "%.1f",
                            (double) fund.savedCents / now.essential)) + " شهر تقريبًا")
                    : w.monthly ? "مش محسوبة من غير مصروف أساسي" : "بتظهر في التقرير الشهري");
            if (w.monthly) w.note("تقدير التغطية مبني على المصروف الأساسي في الشهر المختار، مش متوسط سنة كاملة.");
        }
        w.section("أهداف التوفير التانية");
        for (Goal g : all) {
            if (g == fund) continue;
            w.room(130, "الأهداف وصندوق الطوارئ", "تابع أهداف التوفير");
            goal(w, g);
        }
        if (all.size() == (fund == null ? 0 : 1)) w.note("مفيش أهداف تانية مسجّلة.");
    }

    private static void goal(Writer w, Goal g) {
        w.pair(g.name, pct(g.savedCents, g.targetCents));
        w.bar(g.savedCents, g.targetCents);
        w.pair("المتحوّش من الهدف", money(g.savedCents) + " من " + money(g.targetCents));
        String date = "";
        if (g.targetDate > 0) {
            Calendar c = (Calendar) w.month.clone(); c.setTimeInMillis(g.targetDate);
            date = " · الموعد " + date(c, "d MMMM yyyy");
        }
        w.note("فاضل " + money(Math.max(0, g.targetCents - g.savedCents)) + date);
    }

    private static void appendix(Writer w, Period now) {
        String title = "ملحق الحركات";
        String sub = digit(now.rows.size()) + " حركة مسجّلة · من الأقدم للأحدث · الأرقام بالجنيه المصري";
        w.page(title, sub);
        int[] widths = {76, 75, 109, 160, 99};
        String[] headers = {"التاريخ", "النوع", "الفئة", "الوصف", "المبلغ"};
        w.tableHead(headers, widths);
        List<Expense> list = new ArrayList<>(now.rows);
        list.sort(Comparator.comparingLong((Expense e) -> e.createdAt).thenComparingLong(e -> e.id));
        Calendar c = (Calendar) w.month.clone();
        for (Expense e : list) {
            w.room(76, title, "تابع الحركات · من الأقدم للأحدث");
            w.repeatHead(headers, widths);
            c.setTimeInMillis(e.createdAt);
            String kind = "card_payment".equals(e.kind) ? "سداد كارت" : transfer(e) ? "تحويل"
                    : e.isNonIncomeCredit() ? e.category : "in".equals(e.direction) ? "دخل" : "مصروف";
            w.cells(widths, false, new int[]{0, 0, 0, 0, (transfer(e) || (e.isNonIncomeCredit() && !"refund".equals(e.kind))) ? 0
                    : "in".equals(e.direction) ? w.incomeColor : w.expenseColor}, date(c, "d MMM"), kind, named(e.categoryLabel(), "بدون فئة"),
                    named(e.note, "بدون وصف"), "refund".equals(e.kind) ? delta(e.amountCents)
                            : "out".equals(e.direction) && !transfer(e) ? money(-e.amountCents) : money(e.amountCents));
            if (!e.parts.isEmpty()) {
                for (Map.Entry<String, Long> part : e.parts.entrySet()) {
                    w.room(62, title, "تابع تقسيم الفاتورة");
                    w.repeatHead(headers, widths);
                    w.cells(widths, false, new int[]{0, 0, 0, 0, w.expenseColor}, "", "جزء", part.getKey(), "من الفاتورة أعلاه", money(part.getValue()));
                }
            }
        }
        if (list.isEmpty()) w.note("مفيش حركات مسجّلة في الفترة دي.");
    }

    private static final class Period {
        long in, out, essential, refunds;
        int transfers;
        final Map<String, Long> cats = new HashMap<>(), counts = new HashMap<>(), merchants = new HashMap<>();
        final Map<Long, Long> days = new TreeMap<>();
        final List<Expense> rows;
        Period(List<Expense> rows, Set<String> categories, Calendar from) {
            this.rows = rows;
            Calendar c = (Calendar) from.clone();
            for (Expense e : rows) {
                if (transfer(e)) { transfers++; continue; }
                if ("refund".equals(e.kind)) { out -= e.amountCents; refunds += e.amountCents; }
                if (e.isNonIncomeCredit()) continue;
                if ("in".equals(e.direction)) { in += e.amountCents; continue; }
                out += e.amountCents;
                for (Map.Entry<String, Long> part : e.allocations().entrySet()) {
                    if (categories.contains(part.getKey())) essential += part.getValue();
                    String cat = named(part.getKey(), "بدون فئة");
                    cats.merge(cat, part.getValue(), Long::sum);
                    counts.merge(cat, 1L, Long::sum);
                }
                if (e.note != null && !e.note.trim().isEmpty()) merchants.merge(e.note.trim(), e.amountCents, Long::sum);
                c.setTimeInMillis(e.createdAt);
                days.merge(startDay(c).getTimeInMillis(), e.amountCents, Long::sum);
            }
        }
        long net() { return in - out; }
    }

    private static final class Writer {
        final PdfDocument doc;
        final Typeface reg, bold;
        final Calendar month, last;
        final boolean monthly, demo;
        final int expenseColor, incomeColor, warningText, warningFill;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        PdfDocument.Page page;
        Canvas c;
        int number;
        float y;
        boolean header;
        Writer(Context ctx, PdfDocument doc, Calendar month, Calendar last, boolean monthly, boolean demo) {
            this.doc = doc; this.month = month; this.last = last; this.monthly = monthly; this.demo = demo;
            expenseColor = ctx.getColor(R.color.money_expense);
            incomeColor = ctx.getColor(R.color.money_income);
            warningText = ctx.getColor(R.color.warning_text);
            warningFill = ctx.getColor(R.color.warning_fill);
            reg = Typeface.createFromAsset(ctx.getAssets(), "Cairo-Regular.ttf");
            bold = Typeface.createFromAsset(ctx.getAssets(), "Cairo-Bold.ttf");
        }
        void page(String title, String subtitle) {
            finish();
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++number).create());
            c = page.getCanvas();
            header = false;
            rect(0, 0, PAGE_W, 7, ACCENT);
            text("مصروفي  |  " + (monthly ? date(month, "MMMM yyyy")
                    : date(month, "d MMMM") + " لحد " + date(last, "d MMMM yyyy")), M, 29, W, 11, ACCENT, true, false);
            text(title, M, 54, W, 29, INK, true, false);
            y = 110 + text(subtitle, M, 104, W, 11, MUTED, false, false);
            rect(M, 790, PAGE_W - M, 791, LINE);
            text(demo ? "بيانات تجريبية بالكامل" : "مصروفي · تقرير من سجلات التطبيق",
                    M, 800, W, 10, MUTED, false, false);
            text(digit(number), M, 800, 42, 10, ACCENT, true, true);
        }
        void finish() { if (page != null) { doc.finishPage(page); page = null; } }
        void room(int needed, String title, String sub) { if (y + needed > END) page(title, sub); }
        void section(String name) {
            y += 10; y += text(name, M, y, W, 16, ACCENT, true, false) + 8;
        }
        void note(String text) { y += text(text, M, y + 4, W, 10, MUTED, false, false) + 12; }
        void pair(String label, String value) { cells(new int[]{255, 264}, false, label, value); }
        void warning(String value) {
            rect(M, y, PAGE_W - M, y + 26, warningFill);
            y += text(value, M + 6, y + 4, W - 12, 10, warningText, true, false) + 13;
        }
        void tiles(String[] labels, String[] values) {
            int width = (W - 10 * (labels.length - 1)) / labels.length;
            int right = PAGE_W - M;
            for (int i = 0; i < labels.length; i++) {
                int x = right - width;
                rect(x, y, right, y + 77, i == 0 ? PALE : WARM);
                text(labels[i], x + 11, y + 9, width - 22, 11, MUTED, true, false);
                text(values[i], x + 11, y + 33, width - 22, 17, INK, true, false);
                right = x - 10;
            }
            y += 86;
        }
        void bar(long v, long total) {
            if (total <= 0 || Fmt.hideAmounts) return;
            float share = Math.max(0f, Math.min(1f, (float) v / total));
            rect(M, y + 3, PAGE_W - M, y + 11, LINE);
            rect(PAGE_W - M - W * share, y + 3, PAGE_W - M, y + 11, ACCENT);
            y += 18;
        }
        void tableHead(String[] labels, int[] widths) { cells(widths, true, labels); header = true; }
        void repeatHead(String[] labels, int[] widths) { if (!header) tableHead(labels, widths); }
        void cells(int[] widths, boolean heading, String... values) {
            cells(widths, heading, new int[0], values);
        }
        void cells(int[] widths, boolean heading, int[] colors, String... values) {
            if (heading) rect(M, y, PAGE_W - M, y + 29, WARM);
            int right = PAGE_W - M;
            float h = 0;
            for (int i = 0; i < values.length; i++) {
                int width = widths[i];
                h = Math.max(h, text(values[i], right - width + 6, y + 5, width - 12,
                        11, heading ? ACCENT : i < colors.length && colors[i] != 0 ? colors[i] : INK,
                        heading, false, 2));
                right -= width;
            }
            y += Math.max(29, h + 10);
            rect(M, y - 1, PAGE_W - M, y, LINE);
        }
        void rect(float l, float t, float r, float b, int color) {
            p.setColor(color); c.drawRect(l, t, r, b, p);
        }
        int text(String text, float x, float y, int width, int size, int color, boolean strong, boolean left) {
            return text(text, x, y, width, size, color, strong, left, 3);
        }
        int text(String text, float x, float y, int width, int size, int color, boolean strong, boolean left, int maxLines) {
            TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setTypeface(strong ? bold : reg); tp.setTextSize(size); tp.setColor(color);
            StaticLayout l = StaticLayout.Builder.obtain(text, 0, text.length(), tp, width)
                    .setAlignment(left ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(TextDirectionHeuristics.RTL).setIncludePad(false)
                    .setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
            c.save(); c.translate(x, y); l.draw(c); c.restore();
            return l.getHeight();
        }
    }

    private static boolean transfer(Expense e) {
        return e.isMovement();
    }
    private static List<Map.Entry<String, Long>> ranked(Map<String, Long> map) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(map.entrySet());
        Collections.sort(list, (a, b) -> {
            int cmp = Long.compare(b.getValue(), a.getValue());
            return cmp != 0 ? cmp : a.getKey().compareTo(b.getKey());
        });
        return list;
    }
    private static long value(Map<String, Long> map, String key) { return map.getOrDefault(key, 0L); }
    private static String named(String s, String fallback) { return s == null || s.trim().isEmpty() ? fallback : s.trim(); }
    private static String digit(long n) { return Fmt.digits(Long.toString(n)); }
    private static String money(long n) { return "\u2066" + Fmt.money(n) + "\u2069"; }
    private static String delta(long n) { return n > 0 && !Fmt.hideAmounts ? "\u2066+" + Fmt.money(n) + "\u2069" : money(n); }
    private static String pct(long part, long all) {
        if (Fmt.hideAmounts) return "•••";
        return all > 0 ? "\u2066" + digit(Math.round(part * 100.0 / all)) + "%\u2069" : "غير محسوبة";
    }
    private static Calendar startDay(Calendar x) {
        Calendar c = (Calendar) x.clone();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }
    private static Calendar firstOf(Calendar x) { Calendar c = startDay(x); c.set(Calendar.DAY_OF_MONTH, 1); return c; }
    private static Calendar closing(Card k, Calendar snapshot) {
        Calendar c = firstOf(snapshot);
        if (snapshot.get(Calendar.DAY_OF_MONTH) <= Cards.clampDay(k.closingDay, c)) c.add(Calendar.MONTH, -1);
        c.set(Calendar.DAY_OF_MONTH, Cards.clampDay(k.closingDay, c)); return c;
    }
    private static Calendar opening(Card k, Calendar closing) {
        Calendar c = firstOf(closing);
        if (k.startDay > k.closingDay) c.add(Calendar.MONTH, -1);
        c.set(Calendar.DAY_OF_MONTH, Cards.clampDay(k.startDay, c)); return c;
    }
    private static Calendar paymentDay(Card k, Calendar closing) {
        Calendar c = firstOf(closing); c.add(Calendar.MONTH, 1);
        c.set(Calendar.DAY_OF_MONTH, Cards.clampDay(k.dueDay, c)); return c;
    }
    private static int elapsed(Calendar from, Calendar last, Calendar snapshot) {
        Calendar c = (Calendar) from.clone();
        Calendar through = snapshot.before(last) ? snapshot : last;
        int days = 0;
        while (!c.after(through)) { days++; c.add(Calendar.DATE, 1); }
        return Math.max(1, days);
    }
    private static String format(Calendar c, String pattern, Locale locale) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, locale); f.setTimeZone(c.getTimeZone()); return f.format(c.getTime());
    }
    private static String date(Calendar c, String pattern) { return Fmt.digits(format(c, pattern, AR)); }
}
