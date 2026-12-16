package eg.alaa.masareefy;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Renders the real screens off-device so the UI can be reviewed without a phone.
 * These are renders of the actual layouts and activity code, not mock-ups.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenshotTest {

    private static final int W = 1080;
    private static final int H = 2340;

    @Test public void renderStatementReviewSheet() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            ReportDemo.fill(db);
            Account a = db.accountsFull().get(0);
            java.util.List<StatementCsv.Line> rows = StatementCsv.read(new java.io.StringReader(
                    "Date,Description,Debit,Credit\n2026-11-13,Clinic,1350,\n2026-11-18,Stationery,120,\n2026-11-28,Home,750,\n"), true);
            AccountsActivity screen = Robolectric.buildActivity(AccountsActivity.class).setup().get();
            StatementSheet.show(screen, a, StatementCsv.compare(rows, db.allExpenses(), a.id, a.mask,
                    ReportDemo.day(11, 1).getTimeZone()));
            android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            renderStatementDialog(d, "statement-review.png");
            android.widget.ListView list = findList(d.getWindow().getDecorView());
            org.junit.Assert.assertNotNull(list);
            list.performItemClick(list.getChildAt(1), 1, 1);
            renderStatementDialog(org.robolectric.shadows.ShadowDialog.getLatestDialog(), "statement-detail.png");
        }
    }

    private android.widget.ListView findList(View view) {
        if (view instanceof android.widget.ListView) return (android.widget.ListView) view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup parent = (android.view.ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                android.widget.ListView found = findList(parent.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void renderStatementDialog(android.app.Dialog d, String name) throws Exception {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View root = d.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Bitmap image = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(image));
        try (FileOutputStream out = new FileOutputStream(new File("screens", name))) {
            image.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private void seed() {
        Application app = RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);
        long now = System.currentTimeMillis();
        // A month with several days in it, so today's figure is never the same number as the month's.
        String[] cats = {"اكل", "مواصلات", "بقالة", "فواتير", "ترفيه", "اكل"};
        String[] methods = {"كاش", "كارت", "كارت", "كارت", "كاش", "محفظة"};
        long[] amts = {6000, 1500, 12000, 45000, 8500, 22000};
        String[] notes = {"فطار", "أوبر", "كارفور", "فاتورة النت", "سينما", "عشا بره"};
        int[] daysAgo = {0, 0, 2, 4, 5, 7};
        for (int i = 0; i < cats.length; i++) {
            Expense e = new Expense();
            e.amountCents = amts[i];
            e.category = cats[i];
            e.method = methods[i];
            e.note = notes[i];
            e.createdAt = now - daysAgo[i] * 86400000L - (i + 1) * 60000L;
            e.source = "manual";
            db.insertExpense(e);
        }
        // A small income, so the cycle is overspent by a figure that is its own.
        Expense salary = new Expense();
        salary.amountCents = 30000;
        salary.category = "دخل";
        salary.method = "كاش";
        salary.note = "دخل الشهر";
        salary.direction = "in";
        salary.createdAt = now - 2 * 86400000L;
        salary.source = "manual";
        db.insertExpense(salary);

        // home-accounts-seed: two accounts, one debit with money in it, one credit in the red.
        Account debit = new Account();
        debit.name = "\u0628\u0646\u0643 \u0645\u0635\u0631";
        debit.mask = "733*9025";
        debit.balanceCents = 425000;
        debit.kind = "debit";
        debit.provider = "banquemisr";
        db.saveAccount(debit);
        Account credit = new Account();
        credit.name = "CIB \u0641\u064A\u0632\u0627";
        credit.mask = "5071";
        credit.balanceCents = -900000;
        credit.kind = "credit";
        credit.limitCents = 2000000;
        credit.provider = "cib";
        db.saveAccount(credit);

        // One credit card with an installment on it, so the installment card has a real story.
        Card k = new Card();
        k.name = "CIB";
        k.limitCents = 2000000;
        k.accountId = credit.id;
        k.startDay = 11;
        k.closingDay = 10;
        k.dueDay = 5;
        long cardId = db.insertCard(k);
        java.util.Calendar firstDue = java.util.Calendar.getInstance();
        firstDue.add(java.util.Calendar.MONTH, -9);
        firstDue.set(java.util.Calendar.DAY_OF_MONTH, 20);
        firstDue.set(java.util.Calendar.HOUR_OF_DAY, 0);
        Installment inst = new Installment();
        inst.cardId = cardId;
        inst.name = "\u0622\u064A\u0641\u0648\u0646";
        inst.totalCents = 1800000;
        inst.payments = 18;
        inst.firstDueAt = firstDue.getTimeInMillis();
        inst.category = "\u0645\u0648\u0628\u0627\u064A\u0644";
        inst.remainingCents = -1;
        db.insertInstallment(inst);

        PendingExpense p = new PendingExpense();
        p.amountCents = 31240;
        p.merchant = "NILE MART";
        p.sender = "CIB";
        p.cardLast4 = "3390";
        p.method = "كارت";
        p.category = "اكل";
        p.rawBody = "CIB: purchase of EGP 312.40 on card ending 3390 at NILE MART";
        p.sourceHash = "seed-pending-1";
        p.receivedAt = now;
        db.insertPending(p);
        db.close();
    }

    private void render(Activity a, String name) throws Exception {
        // The shared bottom bar is added in a post(), so let the main looper run before drawing.
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFF06101A);
        root.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream fos = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED " + out.getAbsolutePath() + " " + out.length() + " bytes");
    }

    /** The whole screen, top to bottom, so nothing below the fold is missed in review. */
    private void renderFull(Activity a, String name) throws Exception {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int fullH = Math.max(H, root.getMeasuredHeight());
        root.layout(0, 0, W, fullH);
        Bitmap bmp = Bitmap.createBitmap(W, fullH, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        root.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File out = new File(dir, name);
        FileOutputStream fos = new FileOutputStream(out);
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED " + out.getAbsolutePath() + " " + fullH + "px");
    }

    @Test
    public void renderSeasonal() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        String[][] rows = {{"\u0645\u062f\u0627\u0631\u0633", "9", "1800000"},
                {"\u062a\u0623\u0645\u064a\u0646 \u0627\u0644\u0639\u0631\u0628\u064a\u0629", "3", "540000"},
                {"\u0639\u064a\u062f", "5", "300000"}};
        for (int i = 0; i < rows.length; i++) {
            ExpenseDb.Seasonal it = new ExpenseDb.Seasonal();
            it.name = rows[i][0];
            it.month = Integer.parseInt(rows[i][1]);
            it.amountCents = Long.parseLong(rows[i][2]);
            db.insertSeasonal(it);
        }
        db.close();
        android.content.Intent i = new android.content.Intent(RuntimeEnvironment.getApplication(),
                PlanActivity.class);
        i.putExtra(PlanActivity.EXTRA_TAB, PlanActivity.TAB_OVERVIEW);
        PlanActivity a = Robolectric.buildActivity(PlanActivity.class, i).setup().get();
        renderFull(a, "68-seasonal.png");
    }

    @Test
    public void renderMainScreen() throws Exception {
        seed();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        render(a, "01-main.png");
        renderFull(a, "03-main-full.png");
        android.widget.ListView list = (android.widget.ListView) a.findViewById(R.id.list);
        if (list != null && list.getAdapter() != null) {
            list.setSelection(list.getAdapter().getCount() - 1);
            render(a, "04-main-bottom.png");
        }
    }

    /** A fresh install, with nothing in it: the first screen he sees, so the shape has to hold. */
    @Test
    public void renderEmptyHome() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        render(a, "01b-main-empty.png");
        renderFull(a, "03b-main-empty-full.png");
    }

    /** The shared bottom bar on its own, so every screen's bar can be reviewed in one image. */
    @Test
    public void renderSharedBar() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(app);
        View bar = inflater.inflate(R.layout.nav_bar, null);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(260, View.MeasureSpec.AT_MOST));
        bar.layout(0, 0, W, bar.getMeasuredHeight());
        Bitmap bmp = Bitmap.createBitmap(W, bar.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        bar.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream fos = new FileOutputStream(new File(dir, "14-nav-bar.png"));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED nav bar " + bmp.getHeight() + "px");
    }

    /** المكتبة grouped into sections with a three-across grid, top to bottom. */
    @Test
    public void renderLibrary() throws Exception {
        seed();
        LibraryActivity a = Robolectric.buildActivity(LibraryActivity.class).setup().get();
        renderFull(a, "53-library.png");
    }

    /** حساباتي as three tabs: what he holds, what he owes on cards, and what he owns. */
    @Test
    public void renderAccountsTabs() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Account gold = new Account();
        gold.name = "\u062f\u0647\u0628";
        gold.kind = "asset";
        gold.balanceCents = 2400000L;
        gold.counted = false;
        db.saveAccount(gold);
        db.close();
        AccountsActivity a = Robolectric.buildActivity(AccountsActivity.class).setup().get();
        render(a, "50-accounts-accounts.png");
        tapText(a, "\u0643\u0631\u0648\u062a");
        render(a, "51-accounts-cards.png");
        tapText(a, "\u0623\u0635\u0648\u0644");
        render(a, "52-accounts-assets.png");
    }

    /** The card cycle as he described it: opens the 5th, closes the 10th, paid the 5th after that. */
    @Test
    public void renderCardCycle() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        java.util.List<Card> cards = db.cards();
        long cardId = cards.get(0).id;
        // One purchase inside the open period, on the card, kept apart from the installments.
        Expense e = new Expense();
        e.amountCents = 31240;
        e.category = "\u0627\u0643\u0644";
        e.method = "\u0643\u0627\u0631\u062a";
        e.note = "NILE MART";
        e.accountMask = "5071";
        e.createdAt = System.currentTimeMillis() - 2 * 86400000L;
        e.source = "manual";
        db.insertExpense(e);
        db.close();

        android.content.Intent i = new android.content.Intent(RuntimeEnvironment.getApplication(),
                CardDetailActivity.class);
        i.putExtra(CardDetailActivity.EXTRA_CARD_ID, cardId);
        CardDetailActivity a = Robolectric.buildActivity(CardDetailActivity.class, i).setup().get();
        render(a, "54-card-cycle.png");

        CardActivity list = Robolectric.buildActivity(CardActivity.class).setup().get();
        render(list, "55-cards-list.png");
    }

    /** The add-card form, drawn on its own: the three days of the cycle, up to 31 each. */
    @Test
    public void renderCardForm() throws Exception {
        seed();
        CardActivity host = Robolectric.buildActivity(CardActivity.class).setup().get();
        View form = host.getLayoutInflater().inflate(R.layout.dialog_card, null);
        int width = W - 96;
        form.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = form.getMeasuredHeight() + 96;
        form.layout(0, 0, width, form.getMeasuredHeight());
        Bitmap bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        cv.translate(0, 48);
        form.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream fos = new FileOutputStream(new File(dir, "56-card-form.png"));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED 56-card-form.png " + h + "px");
    }

    /** كل المعاملات with its search box, the direction chips, and the summary of what is left. */
    @Test
    public void renderTransactionsSearch() throws Exception {
        seed();
        TransactionsActivity a = Robolectric.buildActivity(TransactionsActivity.class).setup().get();
        render(a, "57-tx-all.png");
        ((EditText) a.findViewById(R.id.tx_search)).setText("\u0628\u0642\u0627\u0644\u0629");
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        render(a, "58-tx-search.png");
        ((EditText) a.findViewById(R.id.tx_search)).setText("");
        tapText(a, "\u062f\u062e\u0644");
        render(a, "59-tx-income.png");
    }

    /** صندوق الطوارئ once it has money in it: how many months it covers, and what is left. */
    @Test
    public void renderEmergencyFund() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        // Three weeks of everyday spending, so the fund has a monthly essential figure to measure.
        String[] cats = {"\u0627\u0643\u0644", "\u0628\u0642\u0627\u0644\u0629",
                "\u0645\u0648\u0627\u0635\u0644\u0627\u062a", "\u0641\u0648\u0627\u062a\u064a\u0631"};
        long[] amts = {9000L, 15000L, 4000L, 22000L};
        for (int d = 1; d <= 21; d++) {
            Expense e = new Expense();
            e.amountCents = amts[d % amts.length];
            e.category = cats[d % cats.length];
            e.method = "\u0643\u0627\u0634";
            e.note = "\u0645\u0635\u0631\u0648\u0641 \u064a\u0648\u0645";
            e.createdAt = System.currentTimeMillis() - d * 86400000L;
            e.source = "manual";
            db.insertExpense(e);
        }
        Goal fund = new Goal();
        fund.name = "\u0635\u0646\u062f\u0648\u0642 \u0627\u0644\u0637\u0648\u0627\u0631\u0626";
        fund.targetCents = 900000L;
        fund.savedCents = 220000L;
        fund.autoCents = 50000L;
        fund.autoCycle = "\u0634\u0647\u0631";
        db.insertGoal(fund);
        Goal laptop = new Goal();
        laptop.name = "\u0644\u0627\u0628\u062a\u0648\u0628 \u062c\u062f\u064a\u062f";
        laptop.targetCents = 2500000L;
        laptop.savedCents = 600000L;
        db.insertGoal(laptop);
        db.close();

        android.content.Intent i = new android.content.Intent(RuntimeEnvironment.getApplication(),
                PlanActivity.class);
        i.putExtra(PlanActivity.EXTRA_TAB, 1);
        PlanActivity a = Robolectric.buildActivity(PlanActivity.class, i).setup().get();
        renderFull(a, "60-emergency-fund.png");
    }

    @Test
    public void renderReportsScreen() throws Exception {
        seed();
        android.content.Intent i = new android.content.Intent(
                RuntimeEnvironment.getApplication(), PlanActivity.class);
        i.putExtra(PlanActivity.EXTRA_TAB, PlanActivity.TAB_OVERVIEW);
        PlanActivity a = Robolectric.buildActivity(PlanActivity.class, i).setup().get();
        render(a, "05-reports.png");
    }

    /** Presses the tile that carries this text, the way a finger would. */
    private void tapText(Activity a, String text) {
        android.view.ViewGroup root = (android.view.ViewGroup) a.getWindow().getDecorView();
        android.widget.TextView hit = findText(root, text);
        if (hit == null) {
            throw new IllegalStateException("no tile carrying \"" + text + "\" on screen");
        }
        android.view.View v = hit;
        while (v != null && !v.isClickable()) {
            v = (android.view.View) v.getParent();
        }
        if (v == null) {
            throw new IllegalStateException("the tile for \"" + text + "\" is not clickable");
        }
        v.performClick();
    }

    private android.widget.TextView findText(android.view.View v, String text) {
        if (v instanceof android.widget.TextView
                && text.contentEquals(((android.widget.TextView) v).getText())) {
            return (android.widget.TextView) v;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.TextView found = findText(g.getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    public void renderAccountsAndAddFlow() throws Exception {
        seed();
        AccountsActivity acc = Robolectric.buildActivity(AccountsActivity.class).setup().get();
        render(acc, "06-accounts.png");
        renderFull(acc, "06-accounts-full.png");

        AddAccountActivity w = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        render(w, "07-add-step1.png");
        render(w, "08-add-step2-banks.png");
        renderFull(w, "08-add-step2-banks-full.png");

        AddAccountActivity w2 = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        tapText(w2, "محفظة");
        render(w2, "09-add-step2-wallets.png");
        renderFull(w2, "09-add-step2-wallets-full.png");

        tapText(w, "بنك مصر");
        render(w, "10-add-step3.png");
        tapText(w, "الرصيد سالب");
        tapText(w, "التالي");
        render(w, "11-add-review.png");
    }

    @Test
    public void renderSubscriptionPicker() throws Exception {
        seed();
        SubscriptionPickerActivity a =
                Robolectric.buildActivity(SubscriptionPickerActivity.class).setup().get();
        render(a, "13-subscription-picker.png");
        renderFull(a, "13-subscription-picker-full.png");
    }

    /** The loan chips: selected and unselected, on the light card they sit in. */
    @Test
    public void renderLoansScreen() throws Exception {
        seed();
        LoansActivity a = Robolectric.buildActivity(LoansActivity.class).setup().get();
        render(a, "15-loans.png");
        renderFull(a, "15-loans-full.png");
    }

    /** The installment form, with its reminder chips. */
    @Test
    public void renderPlanFormScreen() throws Exception {
        seed();
        android.content.Intent i = new android.content.Intent(
                RuntimeEnvironment.getApplication(), PlanFormActivity.class);
        i.putExtra(PlanFormActivity.EXTRA_MODE, PlanFormActivity.MODE_INST);
        PlanFormActivity a = Robolectric.buildActivity(PlanFormActivity.class, i).setup().get();
        render(a, "16-plan-form.png");
        renderFull(a, "16-plan-form-full.png");
    }

    /** The recurring list: one outgoing line and one incoming, so both amount colours show. */
    @Test
    public void renderRecurringScreen() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        seed();
        ExpenseDb db = new ExpenseDb(app);
        Recurring rent = new Recurring();
        rent.name = "ايجار الشقة";
        rent.amountCents = 450000;
        rent.day = 1;
        rent.direction = "out";
        rent.category = "سكن";
        rent.method = "كاش";
        db.insertRecurring(rent);
        Recurring pay = new Recurring();
        pay.name = "مرتب";
        pay.amountCents = 1200000;
        pay.day = 28;
        pay.direction = "in";
        pay.category = "دخل";
        pay.method = "كاش";
        db.insertRecurring(pay);
        RecurringActivity a = Robolectric.buildActivity(RecurringActivity.class).setup().get();
        render(a, "17-recurring.png");
        renderFull(a, "17-recurring-full.png");
    }

    /**
     * The two loan chips as they appear in the add-loan dialog, drawn on their own because the
     * dialog is a separate window.
     */
    @Test
    public void renderLoanChips() throws Exception {
        seed();
        LoansActivity a = Robolectric.buildActivity(LoansActivity.class).setup().get();
        tapText(a, "أضف سلفة");
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        android.app.Dialog d = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        if (d == null) {
            throw new IllegalStateException("the add-loan dialog did not open");
        }
        View decor = d.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.AT_MOST));
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
        Bitmap bmp = Bitmap.createBitmap(W, Math.max(1, decor.getMeasuredHeight()),
                Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        decor.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream fos = new FileOutputStream(new File(dir, "15b-loan-chips.png"));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED loan dialog " + bmp.getHeight() + "px");
    }

    /** The payments hub with the shared bar, to prove the bar does not sit over its buttons. */
    @Test
    public void renderPaymentsScreen() throws Exception {
        seed();
        PaymentsActivity a = Robolectric.buildActivity(PaymentsActivity.class).setup().get();
        render(a, "19-payments.png");
        renderFull(a, "19-payments-full.png");
    }

    /** الإعدادات, the longest library child, with the bar. */
    @Test
    public void renderSettingsScreen() throws Exception {
        seed();
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        render(a, "20-settings.png");
        renderFull(a, "20-settings-full.png");
    }

    /** Draws any view tree to screens/<name>, for the one-off review renders. */
    private void shotTree(View root, String name, int w, int h) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        Bitmap bmp = Bitmap.createBitmap(w, Math.max(1, root.getMeasuredHeight()),
                Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        root.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream fos = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED " + name + " " + bmp.getHeight() + "px");
    }

    private TextView caption(android.content.Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(0xFF8A7A6B);
        t.setPadding(24, 24, 24, 8);
        return t;
    }

    /** One bar on its own, with room above so the raised disc is never cut by the frame. */
    private void barShot(int variant, String name) throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        android.widget.FrameLayout root = new android.widget.FrameLayout(c);
        root.setBackgroundColor(0xFFFBF7F2);
        root.setClipChildren(false);
        root.setPadding(0, dp(26), 0, dp(10));
        View bar = View.inflate(c, R.layout.nav_bar, null);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        noClip(bar);
        if (variant == 1) {
            // one size up, to compare against the shipped 34dp
            android.widget.ImageView mark =
                    (android.widget.ImageView) bar.findViewById(R.id.nav_aura_icon);
            mark.setLayoutParams(new android.widget.FrameLayout.LayoutParams(dp(38), dp(38)));
            ((android.view.ViewGroup) mark.getParent()).getLayoutParams().height = dp(44);
        } else if (variant == 2) {
            // the star it replaces
            android.widget.ImageView star =
                    (android.widget.ImageView) bar.findViewById(R.id.nav_aura_icon);
            star.setImageResource(R.drawable.ic_spark);
        }
        root.addView(bar, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        Bitmap bmp = Bitmap.createBitmap(W, Math.max(1, root.getMeasuredHeight()),
                Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        root.draw(cv);
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream fos = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        fos.close();
        System.out.println("RENDERED " + name + " " + bmp.getWidth() + "x" + bmp.getHeight());
    }

    /** The mark in the bar as it would ship, then as the button itself, then the star it replaces. */
    @Test
    public void renderMarkComparison() throws Exception {
        barShot(0, "21-mark-bar.png");
        barShot(1, "22-mark-bar-38.png");
        barShot(2, "23-mark-with-star.png");
    }

    /** The mark on its own, large, so the shape can be judged without the disc around it. */
    @Test
    public void renderMarkAlone() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication();
        android.widget.LinearLayout col = new android.widget.LinearLayout(c);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFFFBF7F2);
        col.setPadding(dp(16), dp(16), dp(16), dp(16));
        android.widget.ImageView big = new android.widget.ImageView(c);
        big.setImageResource(R.drawable.ic_mark_a);
        big.setColorFilter(0xFFC4622D);
        col.addView(big, new android.widget.LinearLayout.LayoutParams(dp(200), dp(200)));
        android.widget.ImageView onDark = new android.widget.ImageView(c);
        onDark.setImageResource(R.drawable.ic_mark_a);
        onDark.setColorFilter(0xFFFBF7F2);
        android.widget.FrameLayout disc = new android.widget.FrameLayout(c);
        disc.setBackgroundResource(R.drawable.bg_fab);
        android.widget.FrameLayout.LayoutParams ilp =
                new android.widget.FrameLayout.LayoutParams(dp(46), dp(46));
        ilp.gravity = android.view.Gravity.CENTER;
        ilp.topMargin = dp(14);
        disc.addView(onDark, ilp);
        android.widget.LinearLayout.LayoutParams dlp =
                new android.widget.LinearLayout.LayoutParams(dp(64), dp(64));
        dlp.topMargin = dp(10);
        col.addView(disc, dlp);
        shotTree(col, "24-mark-alone.png", W, 900);
    }

    /** Let the raised middle disc overflow its bar in a render, the way the device frame does. */
    private void noClip(View v) {
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            g.setClipChildren(false);
            g.setClipToPadding(false);
            for (int i = 0; i < g.getChildCount(); i++) {
                noClip(g.getChildAt(i));
            }
        }
    }

    private int dp(int v) {
        return Math.round(v * RuntimeEnvironment.getApplication().getResources()
                .getDisplayMetrics().density);
    }

    /** The new entry sheet on each of its three tabs, drawn from the app itself. */
    @Test
    public void renderEntrySheet() throws Exception {
        seed();
        AddActivity a = Robolectric.buildActivity(AddActivity.class).setup().get();
        renderFull(a, "30-sheet-expense.png");
        a.findViewById(R.id.entry_tab_income).performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        renderFull(a, "31-sheet-income.png");
        a.findViewById(R.id.entry_tab_transfer).performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        renderFull(a, "32-sheet-transfer.png");
    }

    /** The mark's flat top against a pointed one, same box, same scale, so he can pick. */
    @Test
    public void renderMarkTopOptions() throws Exception {
        String flat = "m 91.256,43.595 c -42.332,2.172 -75.995,37.577 -75.995,80.931 0,14.627 3.832,28.349 10.535,40.195 l -8.118,15.765 C 6.548,164.704 0,145.388 0,124.526 0,71.248 42.704,28.053 95.382,28.053 c 0.753,0 1.504,0.009 2.252,0.026 L 111.412,0 h 29.434 v 39.696 c 29.733,16.337 49.918,48.2 49.918,84.829 0,53.279 -42.704,96.473 -95.382,96.473 -16.079,0 -31.229,-4.024 -44.519,-11.132 l 6.712,-13.875 c 11.262,6.107 24.134,9.571 37.807,9.571 44.249,0 80.121,-36.282 80.121,-81.037 0,-27.971 -14.013,-52.633 -35.325,-67.197 v 76.695 L 113.281,108.581 V 50.453 l -33.218,78.891 h 33.218 V 116.68 l 31.141,29.274 -32.179,24.705 V 157.58 H 68.437 L 39.582,222.769 3.874,222.07 91.256,43.595 z";
        String pointed = flat.replace("L 111.412,0 h 29.434 v 39.696",
                "L 111.412,9 L 126.129,0 L 140.846,9 V 39.696");
        String sharper = flat.replace("L 111.412,0 h 29.434 v 39.696",
                "L 111.412,16 L 126.129,0 L 140.846,16 V 39.696");
        drawMark("40-mark-top-flat.png", flat, flat);
        drawMark("41-mark-top-pointed.png", pointed, flat);
        drawMark("42-mark-top-pointed-sharp.png", sharper, flat);
    }

    /** The platform's own SVG path reader, which is what draws a vector drawable anyway. */
    private android.graphics.Path parsePath(String d) throws Exception {
        Class<?> c = Class.forName("android.util.PathParser");
        java.lang.reflect.Method m = c.getMethod("createPathFromPathData", String.class);
        return (android.graphics.Path) m.invoke(null, d);
    }

    /** One mark, drawn as large as the screen allows, on the app's own cream. */
    private void drawMark(String name, String pathData, String boundsFrom) throws Exception {
        android.graphics.Path path = parsePath(pathData);
        android.graphics.Path boundsPath = parsePath(boundsFrom);
        android.graphics.RectF b = new android.graphics.RectF();
        boundsPath.computeBounds(b, true);
        int size = 900;
        float target = 700f;
        float s = Math.min(target / b.width(), target / b.height());
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(0xFFFBF7F2);
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pt.setColor(0xFFC4622D);
        pt.setStyle(android.graphics.Paint.Style.FILL);
        cv.save();
        cv.translate((size - b.width() * s) / 2f, (size - b.height() * s) / 2f);
        cv.scale(s, s);
        cv.translate(-b.left, -b.top);
        cv.drawPath(path, pt);
        cv.restore();
        File dir = new File("screens");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        FileOutputStream out = new FileOutputStream(new File(dir, name));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    /** The sheet laid out on a real screen height, so the pinned keypad and the save row show as they land. */
    @Test
    public void renderEntrySheetOnScreen() throws Exception {
        seed();
        AddActivity a = Robolectric.buildActivity(AddActivity.class).setup().get();
        render(a, "33-sheet-screen-expense.png");
        a.findViewById(R.id.entry_tab_income).performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        render(a, "34-sheet-screen-income.png");
        a.findViewById(R.id.entry_tab_transfer).performClick();
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        render(a, "35-sheet-screen-transfer.png");
    }

    /** The home page about every account, and the same page narrowed to one. */
    @Test
    public void renderHomeAccountFilter() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Account bank = new Account();
        bank.name = "بنك مصر";
        bank.mask = "733*9025";
        bank.provider = "banquemisr";
        bank.balanceCents = 812500L;
        db.saveAccount(bank);
        Account wallet = new Account();
        wallet.name = "محفظة فودافون";
        wallet.mask = "010*5599";
        wallet.provider = "vodafone";
        wallet.balanceCents = 145000L;
        db.saveAccount(wallet);

        Goal goal = new Goal();
        goal.name = "طوارئ";
        goal.targetCents = 5000000L;
        goal.autoCents = 50000L;
        goal.autoCycle = "شهر";
        db.insertGoal(goal);

        Recurring bill = new Recurring();
        bill.name = "النت";
        bill.amountCents = 32000L;
        bill.day = 28;
        bill.direction = "out";
        bill.category = "فواتير";
        bill.active = true;
        db.insertRecurring(bill);

        // No bank message waiting for review on this screen: that card is real, but a demo entry in
        // it would read as a finished feature to anyone looking at the render.
        java.util.List<PendingExpense> waiting = db.pendingList();
        for (int i = 0; i < waiting.size(); i++) {
            db.deletePending(waiting.get(i).id);
        }

        // Two salaries on the 24th, so the payday is learned rather than guessed.
        java.util.Calendar c = java.util.Calendar.getInstance();
        for (int k = 0; k < 2; k++) {
            Expense salary = new Expense();
            salary.amountCents = 1200000L;
            salary.category = "راتب";
            salary.method = "بنك مصر";
            salary.note = "المرتب";
            salary.direction = "in";
            java.util.Calendar d = (java.util.Calendar) c.clone();
            d.add(java.util.Calendar.MONTH, -k);
            d.set(java.util.Calendar.DAY_OF_MONTH, 24);
            salary.createdAt = d.getTimeInMillis();
            db.insertExpense(salary);
        }

        MainActivity all = Robolectric.buildActivity(MainActivity.class).setup().get();
        renderFull(all, "36-home-all-accounts.png");

        RuntimeEnvironment.getApplication().getSharedPreferences("masrofi", 0)
                .edit().putLong("home_account_filter", bank.id).commit();
        MainActivity one = Robolectric.buildActivity(MainActivity.class).setup().get();
        renderFull(one, "37-home-one-account.png");
    }

    /** The home page as the phone shows it, fold and all, filled the way the device proof fills it. */
    @Test
    public void renderHomeOnScreen() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        DemoSeed.fill(db);
        MainActivity home = Robolectric.buildActivity(MainActivity.class).setup().get();
        render(home, "38-home-screen.png");
    }

    /** The plan screen with the payday row and the month-boundary switch, on a real screen height. */
    @Test
    public void renderPlanFormPayday() throws Exception {
        seed();
        android.content.Intent i = new android.content.Intent(RuntimeEnvironment.getApplication(),
                PlanFormActivity.class);
        i.putExtra("mode", PlanFormActivity.MODE_INCOME);
        i.putExtra("name", "المرتب");
        i.putExtra("category", "راتب");
        PlanFormActivity a = Robolectric.buildActivity(PlanFormActivity.class, i).setup().get();
        render(a, "39-plan-payday.png");
        renderFull(a, "39-plan-payday-full.png");
    }

    /** One bank whose numbers do not match, next to one that is fine, on the screen and on the home row. */
    @Test
    public void renderAccountsMismatch() throws Exception {
        seed();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Account good = new Account();
        good.name = "بنك مصر";
        good.mask = "733*9025";
        good.provider = "banquemisr";
        good.balanceCents = 450000L;
        db.saveAccount(good);
        Account off = new Account();
        off.name = "CIB";
        off.mask = "512*7788";
        off.provider = "cib";
        off.balanceCents = -120000L;
        db.saveAccount(off);
        Account card = new Account();
        card.name = "فيزا CIB";
        card.kind = "credit";
        card.provider = "cib";
        card.limitCents = 2000000L;
        card.balanceCents = -350000L;
        db.saveAccount(card);

        AccountsActivity acc = Robolectric.buildActivity(AccountsActivity.class).setup().get();
        renderFull(acc, "25-accounts-mismatch.png");
        MainActivity home = Robolectric.buildActivity(MainActivity.class).setup().get();
        render(home, "26-home-mismatch.png");
    }

    @Test
    public void renderCategoriesScreen() throws Exception {
        seed();
        CategoryActivity a = Robolectric.buildActivity(CategoryActivity.class).setup().get();
        render(a, "02-categories.png");
    }
}
