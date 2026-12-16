package eg.alaa.masareefy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.animation.DecelerateInterpolator;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import android.widget.ProgressBar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    /** An action the library asks the home screen to run, because it lives on this screen. */
    public static final String EXTRA_ACTION = "eg.alaa.masareefy.action";

    private static final int REQ_SMS = 41;
    private static final int REQ_NOTIFY = 43;
    private static final int REQ_WRITE = 42;

    private static final int[] PALETTE = {
            0xFFF4C21B, 0xFFB47CFF, 0xFF43D68B, 0xFF4FA8F5, 0xFFFF8A65,
            0xFF64D2C0, 0xFFE57373, 0xFF9FA8DA, 0xFFFFD54F, 0xFF4DB6AC,
            0xFFF06292, 0xFF7986CB, 0xFF81C784, 0xFFA1887F, 0xFF90A4AE
    };

    private static WeakReference<MainActivity> CURRENT = new WeakReference<MainActivity>(null);

    private ExpenseDb db;
    private ExpenseAdapter adapter;
    private ListView list;
    private TextView todayTotal;
    /** How many recent entries the home previews; the rest live behind عرض الكل. */
    private static final int HOME_LIST_LIMIT = 3;

    private TextView monthTotal;
    private TextView emptyView;
    private LinearLayout pendingCard;
    private LinearLayout pendingContainer;
    private LinearLayout mixBar;
    private LinearLayout mixLegend;
    private TextView mixTotal;
    private TextView mixAnalysis;
    private TextView monthIncome;
    private TextView monthLeft;
    private TextView forecastLine;
    private TextView statBiggest;
    private TextView statAvg;
    private TextView statIncome;
    private TextView essentialSplit;
    private TextView dirOut;
    private TextView dirIn;
    private String direction = "out";
    private Uri lastExportUri;
    private TextView btnAddView;
    private ViewGroup categoryChips;
    private ViewGroup methodChips;
    private EditText amountInput;
    private EditText noteInput;

    private List<Cat> cats = new ArrayList<Cat>();
    private List<Cat> catsOut = new ArrayList<Cat>();
    private List<Cat> catsIn = new ArrayList<Cat>();
    private final Map<String, Cat> catByName = new HashMap<String, Cat>();
    private String[] methods;
    private int selectedCategory = 0;
    private int selectedMethod = 0;
    private View hero;
    private long shownTodaySum = -1L;
    private boolean animateNextRow;

    static void refreshIfVisible() {
        final MainActivity a = CURRENT.get();
        if (a == null) {
            return;
        }
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                a.refresh();
            }
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_main);

        openBackupIfAsked(getIntent());

        Fonts.load(this);
        db = new ExpenseDb(this);
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            StarterAccounts.apply(this, db);
        }
        methods = getResources().getStringArray(R.array.methods);
        loadCategories();

        homeAccountFilter = getSharedPreferences(PREFS_HOME, MODE_PRIVATE)
                .getLong(KEY_HOME_ACCOUNT, 0L);
        // A debug build can be told which account to open on, so the device proof can show both
        // states without tapping through a dialog. Release builds ignore the extra entirely.
        boolean debuggable = (getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        // The plan form is not exported, so a debug build opens it for itself when the device
        // proof asks. Release builds ignore the extra.
        if (debuggable && getIntent() != null && getIntent().hasExtra("money_colour_preview")) {
            MoneyColourProof.open(this, db, getIntent().getStringExtra("money_colour_preview"));
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("open_plan")) {
            android.content.Intent form = new android.content.Intent(this, PlanFormActivity.class);
            form.putExtra(PlanFormActivity.EXTRA_MODE,
                    getIntent().getStringExtra("open_plan"));
            form.putExtra(PlanFormActivity.EXTRA_NAME, "المرتب");
            form.putExtra(PlanFormActivity.EXTRA_CATEGORY, "راتب");
            startActivity(form);
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("open_cards")) {
            String which = getIntent().getStringExtra("open_cards");
            List<Card> held = db.cards();
            if ("detail".equals(which) && !held.isEmpty()) {
                android.content.Intent detail = new android.content.Intent(this,
                        CardDetailActivity.class);
                detail.putExtra(CardDetailActivity.EXTRA_CARD_ID, held.get(0).id);
                startActivity(detail);
            } else if (!"detail".equals(which)) {
                startActivity(new android.content.Intent(this, CardActivity.class));
            }
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("open_plan_goals")) {
            android.content.Intent goals = new android.content.Intent(this, PlanActivity.class);
            goals.putExtra(PlanActivity.EXTRA_TAB, getIntent().getIntExtra("open_plan_goals", 1));
            startActivity(goals);
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("open_tx")) {
            startActivity(new android.content.Intent(this, TransactionsActivity.class));
        }
        if (debuggable && getIntent() != null && getIntent().getBooleanExtra("statement_preview", false)) {
            Intent p = new Intent(this, AccountsActivity.class);
            startActivity(p.putExtra("statement_preview", true));
        }
        if (debuggable && getIntent() != null && getIntent().getBooleanExtra("split_preview", false)) {
            Intent p = new Intent(this, AddActivity.class);
            startActivity(p.putExtra("split_preview", true));
        }
        if (debuggable && getIntent() != null && getIntent().getBooleanExtra("fee_preview", false)) {
            startActivity(new Intent(this, AddActivity.class).putExtra("fee_preview", true));
        }
        // The device proof cannot tap through a share sheet, so a debug build can be told to write
        // the month's report and say where it landed. Release builds ignore the extra entirely.
        if (debuggable && getIntent() != null && getIntent().hasExtra("make_report")) {
            try (ExpenseDb reportDemo = new ExpenseDb(this, null)) {
                ReportDemo.fill(reportDemo);
                java.io.File f = MonthReport.build(this, reportDemo, ReportDemo.day(11, 1),
                        ReportDemo.day(12, 8), true);
                android.util.Log.i("masareefy-report",
                        "written " + f.getAbsolutePath() + " bytes=" + f.length());
            } catch (Exception e) {
                android.util.Log.e("masareefy-report", "failed", e);
            }
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("seed_demo")) {
            DemoSeed.fill(db);
        }
        if (debuggable && getIntent() != null && getIntent().hasExtra("home_account")) {
            long wanted = getIntent().getLongExtra("home_account", 0L);
            if (wanted < 0L) {
                List<Account> held = db.accountsFull();
                wanted = held.isEmpty() ? 0L : held.get(0).id;
            }
            homeAccountFilter = wanted;
            getSharedPreferences(PREFS_HOME, MODE_PRIVATE).edit()
                    .putLong(KEY_HOME_ACCOUNT, wanted).apply();
        }
        list = (ListView) findViewById(R.id.list);
        View header = LayoutInflater.from(this).inflate(R.layout.header_main, list, false);
        list.addHeaderView(header, null, false);

        todayTotal = (TextView) header.findViewById(R.id.today_total);
        monthTotal = (TextView) header.findViewById(R.id.month_total);
        emptyView = (TextView) header.findViewById(R.id.empty);
        mixBar = (LinearLayout) header.findViewById(R.id.mix_bar);
        mixLegend = (LinearLayout) header.findViewById(R.id.mix_legend);
        mixTotal = (TextView) header.findViewById(R.id.mix_total);
        mixAnalysis = (TextView) header.findViewById(R.id.mix_analysis);
        if (mixAnalysis != null) {
            mixAnalysis.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(MainActivity.this, PlanActivity.class);
                    i.putExtra(PlanActivity.EXTRA_TAB, PlanActivity.TAB_OVERVIEW);
                    startActivity(i);
                }
            });
        }
        monthIncome = (TextView) header.findViewById(R.id.month_income);
        monthLeft = (TextView) header.findViewById(R.id.month_left);
        forecastLine = (TextView) header.findViewById(R.id.forecast_line);
        statBiggest = (TextView) header.findViewById(R.id.stat_biggest);
        statAvg = (TextView) header.findViewById(R.id.stat_avg);
        statIncome = (TextView) header.findViewById(R.id.stat_income);
        essentialSplit = (TextView) header.findViewById(R.id.essential_split);
        final TextView eye = (TextView) header.findViewById(R.id.btn_eye);
        eye.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Fmt.hideAmounts = !Fmt.hideAmounts;
                eye.setText(Fmt.hideAmounts ? "\u25CC" : "\u25C9");
                refresh();
            }
        });
        dirOut = (TextView) header.findViewById(R.id.dir_out);
        dirIn = (TextView) header.findViewById(R.id.dir_in);
        pendingCard = (LinearLayout) header.findViewById(R.id.pending_card);
        pendingContainer = (LinearLayout) header.findViewById(R.id.pending_container);
        hero = header.findViewById(R.id.hero);
        categoryChips = (ViewGroup) header.findViewById(R.id.chips_category);
        methodChips = (ViewGroup) header.findViewById(R.id.chips_method);
        amountInput = (EditText) header.findViewById(R.id.input_amount);
        amountInput.setSelectAllOnFocus(true);
        final TextView amountPlaceholder = (TextView) header.findViewById(R.id.amount_placeholder);
        if (amountPlaceholder != null) {
            amountInput.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void afterTextChanged(android.text.Editable e) {
                    amountPlaceholder.setVisibility(e.length() == 0 ? View.VISIBLE : View.GONE);
                }

                @Override
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }
            });
        }
        noteInput = (EditText) header.findViewById(R.id.input_note);

        btnAddView = (TextView) header.findViewById(R.id.btn_add);
        final TextView btnAdd = btnAddView;
        final String action = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_ACTION);
        if ("export".equals(action) || "rules".equals(action)) {
            header.post(new Runnable() {
                @Override
                public void run() {
                    if ("export".equals(action)) {
                        exportCsv();
                    } else {
                        showMerchantRules();
                    }
                }
            });
        }
        View accountPill = header.findViewById(R.id.account_pill);
        if (accountPill != null) {
            accountPill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickHomeAccount(v);
                }
            });
        }
        View btnBell = header.findViewById(R.id.btn_bell);
        if (btnBell != null) {
            btnBell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, InstallmentsActivity.class));
                }
            });
        }
        // The add button floats over the list, not inside the header, so look for it on the activity.
        TextView openEntry = (TextView) findViewById(R.id.btn_add_expense);
        if (openEntry != null) {
            openEntry.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, AddActivity.class));
                }
            });
        }

        buildCategoryChips();
        buildChips(methodChips, methods, false);

        btnAdd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addManual();
            }
        });
        dirOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setDirection("out");
            }
        });
        dirIn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setDirection("in");
            }
        });

        adapter = new ExpenseAdapter(this);
        adapter.onRecipientNamed(this::refresh);
        list.setAdapter(adapter);
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                int idx = position - list.getHeaderViewsCount();
                if (idx < 0 || idx >= adapter.getCount()) {
                    return false;
                }
                confirmDelete(adapter.getItem(idx));
                return true;
            }
        });

        findViewById(R.id.nav_tx).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TransactionsActivity.class));
            }
        });
        findViewById(R.id.nav_aura).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAura();
            }
        });
        findViewById(R.id.nav_plan).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // التقارير is the analysis screen the app already has: the overview tab of الخطة.
                Intent i = new Intent(MainActivity.this, PlanActivity.class);
                i.putExtra(PlanActivity.EXTRA_TAB, PlanActivity.TAB_OVERVIEW);
                startActivity(i);
            }
        });
        findViewById(R.id.nav_library).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, LibraryActivity.class));
            }
        });
        View setBudget = header.findViewById(R.id.set_budget);
        if (setBudget != null) {
            setBudget.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, CategoryActivity.class));
                }
            });
        }
        View gear = header.findViewById(R.id.btn_gear);
        if (gear != null) {
            gear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                }
            });
        }
        View search = header.findViewById(R.id.btn_search);
        if (search != null) {
            search.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, TransactionsActivity.class));
                }
            });
        }

        setDirection("out");
        Fonts.markBold(todayTotal);
        Fonts.markBold(monthTotal);
        Fonts.markBold(monthIncome);
        Fonts.markBold(monthLeft);
        Fonts.apply(getWindow().getDecorView());
        refresh();
        if (getIntent() != null && getIntent().getBooleanExtra("aura", false)) {
            findViewById(android.R.id.content).post(new Runnable() {
                @Override
                public void run() {
                    showAura();
                }
            });
        }

        SharedPreferences prefs = getSharedPreferences("masrofi", MODE_PRIVATE);
        if (!hasSmsPermission() && !prefs.getBoolean("sms_asked", false)) {
            showSmsIntro();
        }
    }

    /**
     * A door for the test harness only: it hands the backup screen a path inside the app's own
     * folder, which no other app can write to, so this exposes nothing. The launcher screen is
     * exported, the backup screen is not, so the harness asks through here.
     */
    private void openBackupIfAsked(Intent i) {
        if (i == null || !i.hasExtra("backup")) {
            return;
        }
        Intent b = new Intent(this, BackupActivity.class);
        b.putExtra("export", i.getStringExtra("export"));
        b.putExtra("import", i.getStringExtra("import"));
        startActivity(b);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        openBackupIfAsked(i);
    }

    private final android.content.BroadcastReceiver reportDateChanged = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            refreshReportReminder();
        }
    };

    private void refreshReportReminder() {
        ReportReminder.show(this, db, findViewById(R.id.report_reminder));
    }

    /**
     * The midnight inventory, as a card for when the notification cannot reach him: a declined
     * permission costs him the notification, never the job. It names the day, so it can only mean
     * the one that just ended.
     */
    private void renderCashCard() {
        View card = findViewById(R.id.cash_card);
        if (card == null || db == null) {
            return;
        }
        final long now = System.currentTimeMillis();
        if (!CashInventory.pending(db, now)) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        final String day = CashInventory.lastEndedDay(now);
        ((TextView) findViewById(R.id.cash_text)).setText(
                getString(R.string.cash_card_text, CashInventory.label(day)));
        findViewById(R.id.cash_open).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, CashCountActivity.class);
                i.putExtra(CashCountActivity.EXTRA_DAY, day);
                startActivity(i);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        CURRENT = new WeakReference<MainActivity>(this);
        android.content.IntentFilter dateChanges = new android.content.IntentFilter(Intent.ACTION_DATE_CHANGED);
        dateChanges.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        dateChanges.addAction(Intent.ACTION_TIME_CHANGED);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(reportDateChanged, dateChanges, android.content.Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(reportDateChanged, dateChanges);
        }
        refreshReportReminder();
        renderCashCard();
        renderRoscaCard();
        Reminders.scheduleAll(this);
        askNotificationsIfNeeded();
        RecurringEngine.apply(this);
        InstallmentEngine.apply(this);
        loadCategories();
        buildCategoryChips();
        refresh();
    }

    private void setDirection(String d) {
        direction = d;
        if (dirOut != null) {
            dirOut.setSelected("out".equals(d));
            dirIn.setSelected("in".equals(d));
        }
        if (btnAddView != null) {
            btnAddView.setText("in".equals(d) ? R.string.add_income : R.string.add);
        }
        if (amountInput != null) {
            amountInput.setTextColor(getColor(R.color.ink_text));
        }
        selectedCategory = 0;
        loadCategories();
        buildCategoryChips();
    }

    private void loadCategories() {
        catsOut = db.categories("expense");
        catsIn = db.categories("income");
        cats = "in".equals(direction) ? catsIn : catsOut;
        catByName.clear();
        for (int i = 0; i < catsOut.size(); i++) {
            catByName.put(catsOut.get(i).name, catsOut.get(i));
        }
        for (int i = 0; i < catsIn.size(); i++) {
            catByName.put(catsIn.get(i).name, catsIn.get(i));
        }
        if (selectedCategory >= cats.size()) {
            selectedCategory = 0;
        }
        if (adapter != null) {
            adapter.setCats(catByName);
        }
    }

    private void buildCategoryChips() {
        if (categoryChips == null) {
            return;
        }
        categoryChips.removeAllViews();
        // Four to a row, and a short last row is centred instead of leaving a hole on one side.
        final int perRow = 4;
        LinearLayout row = null;
        for (int i = 0; i < cats.size(); i++) {
            final Cat k = cats.get(i);
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                categoryChips.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                int inLastRow = cats.size() - i;
                if (inLastRow < perRow) {
                    row.addView(chipSpacer((perRow - inLastRow) / 2f));
                }
            }
            TextView tv = new TextView(this);
            tv.setMaxLines(1);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setText(k.name);
            tv.setTextSize(12.5f);
            tv.setPadding(dp(9), dp(7), dp(9), dp(7));
            tv.setCompoundDrawablePadding(dp(5));
            tv.setCompoundDrawables(null, null, Icons.tinted(this, k.name, k.color, 15), null);
            tv.setTag(R.id.tag_chip_accent, Integer.valueOf(k.color));
            Fonts.apply(tv);
            android.widget.FrameLayout cell = new android.widget.FrameLayout(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(dp(3), dp(3), dp(3), dp(3));
            cell.addView(tv, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.CENTER));
            final int idx = i;
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedCategory = idx;
                    syncChips(categoryChips, idx);
                }
            });
            row.addView(cell, clp);
            if (i == cats.size() - 1) {
                int inRow = (i % perRow) + 1;
                if (inRow < perRow) {
                    row.addView(chipSpacer((perRow - inRow) / 2f));
                }
            }
        }
        syncChips(categoryChips, Math.min(selectedCategory, Math.max(0, cats.size() - 1)));
        resetScroll(categoryChips);
    }

    private void resetScroll(View chips) {
        if (chips == null) {
            return;
        }
        final View parent = (View) chips.getParent();
        if (parent == null) {
            return;
        }
        parent.post(new Runnable() {
            @Override
            public void run() {
                parent.scrollTo(0, 0);
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(reportDateChanged);
        MainActivity a = CURRENT.get();
        if (a == this) {
            CURRENT = new WeakReference<MainActivity>(null);
        }
    }

    private int accentFor(boolean isCategory, String value) {
        return isCategory ? colorFor(value) : getResources().getColor(R.color.accent);
    }

    private GradientDrawable roundRect(int accent, int fillAlpha, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(radiusDp));
        d.setColor((accent & 0x00FFFFFF) | ((fillAlpha & 0xFF) << 24));
        if (strokeColor != 0) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    /** Filled tint of the chip's own color with a soft outer ring. */
    private Drawable ring(int accent, int fillAlpha) {
        LayerDrawable layer = new LayerDrawable(new Drawable[]{
                roundRect(accent, 0x2A, 18, 0),
                roundRect(accent, fillAlpha, 16, accent)
        });
        layer.setLayerInset(1, dp(2), dp(2), dp(2), dp(2));
        return layer;
    }

    private Drawable chipBackground(int accent, boolean selected) {
        StateListDrawable sl = new StateListDrawable();
        if (selected) {
            sl.addState(new int[]{android.R.attr.state_pressed}, ring(accent, 0x59));
            sl.addState(new int[]{}, ring(accent, 0x2E));
        } else {
            sl.addState(new int[]{android.R.attr.state_pressed}, roundRect(accent, 0x26, 16, accent));
            sl.addState(new int[]{}, getResources().getDrawable(R.drawable.bg_chip));
        }
        return sl;
    }

    private void styleChip(TextView tv, boolean selected) {
        Object tag = tv.getTag(R.id.tag_chip_accent);
        int accent = tag instanceof Integer ? ((Integer) tag).intValue()
                : getResources().getColor(R.color.accent);
        tv.setBackground(chipBackground(accent, selected));
        if (selected) {
            tv.setTextColor(accent);
            tv.setTypeface(Fonts.semi());
            tv.setElevation(dp(5));
        } else {
            tv.setTextColor(getResources().getColor(R.color.muted));
            tv.setTypeface(Fonts.regular());
            tv.setElevation(0);
        }
    }

    private void animateTodayTotal(final long from, final long to) {
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(450);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = a.getAnimatedFraction();
                todayTotal.setText(Fmt.money(Math.round(from + (to - from) * f)));
            }
        });
        anim.start();
    }

    private void playAddMotion() {
        if (hero != null) {
            hero.animate().cancel();
            hero.setScaleX(1f);
            hero.setScaleY(1f);
            hero.animate().scaleX(1.015f).scaleY(1.015f).setDuration(130)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            hero.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
                        }
                    }).start();
        }
        if (list == null) {
            return;
        }
        list.post(new Runnable() {
            @Override
            public void run() {
                View row = list.getChildAt(list.getHeaderViewsCount());
                if (row == null) {
                    return;
                }
                row.setAlpha(0f);
                row.setTranslationY(-dp(12));
                row.animate().alpha(1f).translationY(0f).setDuration(240).start();
            }
        });
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private String defaultCategory() {
        if (catByName.containsKey("أخرى")) {
            return "أخرى";
        }
        return cats.isEmpty() ? "" : cats.get(cats.size() - 1).name;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int colorFor(String category) {
        Cat k = catByName.get(category);
        if (k != null) {
            return k.color;
        }
        return PALETTE[Math.abs(category == null ? 0 : category.hashCode()) % PALETTE.length];
    }

    private void buildChips(final ViewGroup parent, final String[] values, final boolean isCategory) {
        parent.removeAllViews();
        for (int i = 0; i < values.length; i++) {
            TextView tv = new TextView(this);
            tv.setText(values[i]);
            tv.setTextSize(12.5f);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setPadding(dp(14), dp(8), dp(14), dp(8));
            tv.setTag(R.id.tag_chip_accent, Integer.valueOf(accentFor(isCategory, values[i])));
            Fonts.apply(tv);
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            tv.setLayoutParams(lp);
            final int idx = i;
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (isCategory) {
                        selectedCategory = idx;
                        syncChips(parent, idx);
                    } else {
                        selectedMethod = idx;
                        syncChips(parent, idx);
                    }
                }
            });
            parent.addView(tv);
        }
        syncChips(parent, isCategory ? selectedCategory : selectedMethod);
        resetScroll(parent);
    }

    private void syncChips(ViewGroup parent, int selected) {
        applyChipSelection(parent, selected, new int[]{0});
    }

    /** Walks the rows, so a chip keeps its place even though the chips are nested in cells now. */
    private void applyChipSelection(ViewGroup parent, int selected, int[] counter) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView) {
                int index = counter[0]++;
                child.setSelected(index == selected);
                styleChip((TextView) child, index == selected);
            } else if (child instanceof ViewGroup) {
                applyChipSelection((ViewGroup) child, selected, counter);
            }
        }
    }

    private View chipSpacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, weight));
        return v;
    }

    /**
     * The plan he is actually paying off right now, on the home screen: which payment he is on,
     * out of how many, and what is left on it. Tapping it opens the plans.
     */
    /** 0 means every account; anything else narrows the home page to that one. */
    private long homeAccountFilter;
    private static final String PREFS_HOME = "masrofi";
    private static final String KEY_HOME_ACCOUNT = "home_account_filter";

    /** حساباتي on the home screen: what each account holds, credit in red when it is negative. */
    private void renderAccountsRow() {
        View block = findViewById(R.id.accounts_block);
        LinearLayout logos = (LinearLayout) findViewById(R.id.accounts_logos);
        if (block == null || logos == null) {
            return;
        }
        List<Account> all = db.moneyAccounts();
        Account picked = null;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id == homeAccountFilter) {
                picked = all.get(i);
            }
        }
        if (picked == null) {
            homeAccountFilter = 0L;
        }
        List<Account> accounts = picked == null ? all : java.util.Collections.singletonList(picked);
        logos.removeAllViews();
        long total = 0L;
        boolean mismatch = false;
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            // The row is the money he has, so a card's debt does not shrink it. What the cards owe
            // is on their own rows and in صافي الثروة, which is the figure that nets debt out.
            if (!"credit".equals(a.kind)) {
                total += a.countedCents();
            }
            mismatch |= a.needsReconcile();
        }
        TextView count = (TextView) findViewById(R.id.accounts_all);
        if (count != null) {
            String label = picked != null ? picked.name
                    : getString(R.string.accounts_count_fmt, Integer.valueOf(accounts.size()));
            if (mismatch) {
                label = label + " · " + getString(R.string.accounts_needs_jard);
            }
            count.setText(label);
        }
        TextView pillName = (TextView) findViewById(R.id.account_pill_name);
        if (pillName != null) {
            pillName.setText(picked == null ? getString(R.string.all_accounts) : picked.name);
        }
        TextView totalView = (TextView) findViewById(R.id.accounts_total);
        if (totalView != null) {
            // A minus in an RTL line drifts to the wrong end of the number: pin the run left-to-right.
            totalView.setText("\u200E" + Fmt.money(total) + " " + getString(R.string.egp));
            MoneyColor.set(totalView, R.color.ink_text);
        }
        // The stacked logos: one circle per account, overlapping, the way his home stacks them.
        int shown = Math.min(accounts.size(), 3);
        for (int i = 0; i < shown; i++) {
            final Account a = accounts.get(i);
            FrameLayout dot = new FrameLayout(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xFFFFFFFF);
            d.setStroke(dp(2), getResources().getColor(R.color.card));
            dot.setBackground(d);
            // The bank marks are square icons: clip each one to the circle it sits in.
            dot.setClipToOutline(true);
            Providers.Provider pr = Providers.bySlug(a.provider);
            int logoRes = pr == null ? 0 : pr.logoRes(this);
            if (logoRes != 0) {
                // The bank's own mark, the way his row stacks the real CIB and NBE icons.
                ImageView mark = new ImageView(this);
                mark.setImageDrawable(circleLogo(logoRes, dp(22)));
                mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                mlp.setMargins(dp(3), dp(3), dp(3), dp(3));
                dot.addView(mark, mlp);
            } else {
                TextView initial = new TextView(this);
                initial.setText(a.name.length() == 0 ? "?" : a.name.substring(0, 1));
                initial.setTextSize(11);
                initial.setTextColor(getResources().getColor(R.color.muted));
                initial.setGravity(android.view.Gravity.CENTER);
                Fonts.markBold(initial);
                dot.addView(initial, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(26), dp(26));
            if (i > 0) {
                lp.setMarginStart(dp(-6));
            }
            dot.setLayoutParams(lp);
            logos.addView(dot);
        }
        final TextView eye = (TextView) findViewById(R.id.accounts_eye);
        if (eye != null) {
            eye.setText(Fmt.hideAmounts ? "\u25CC" : "\u25C9");
            eye.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Fmt.hideAmounts = !Fmt.hideAmounts;
                    refresh();
                }
            });
        }
        final View pill = findViewById(R.id.accounts_all);
        if (pill != null) {
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickHomeAccount(pill);
                }
            });
        }
        block.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AccountsActivity.class));
            }
        });
        block.setVisibility(View.VISIBLE);
    }

    /** Which account the home page is about: all of them, or one. */
    private void pickHomeAccount(View anchor) {
        final List<Account> accounts = db.moneyAccounts();
        final String[] labels = new String[accounts.size() + 1];
        labels[0] = getString(R.string.home_filter_all);
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            labels[i + 1] = a.name + " · " + Fmt.money(a.countedCents()) + " " + getString(R.string.egp);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.home_filter_title)
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        homeAccountFilter = which == 0 ? 0L : accounts.get(which - 1).id;
                        getSharedPreferences(PREFS_HOME, MODE_PRIVATE).edit()
                                .putLong(KEY_HOME_ACCOUNT, homeAccountFilter).apply();
                        refresh();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * «أموالك تكفيك الشهر»: the daily number, the pace it reads at, and the period it is measured
     * over. The arithmetic lives in SpendToday; this only puts it on the screen.
     */
    private void renderEnoughCard() {
        View card = findViewById(R.id.enough_card);
        if (card == null) {
            return;
        }
        SpendToday.Result r = SpendToday.of(db, java.util.Calendar.getInstance());
        TextView daily = (TextView) findViewById(R.id.enough_daily);
        TextView line = (TextView) findViewById(R.id.enough_line);
        TextView note = (TextView) findViewById(R.id.enough_note);
        TextView pace = (TextView) findViewById(R.id.enough_pace);

        if (daily != null) {
            daily.setText("\u200E" + Fmt.money(r.dailyCents) + " " + getString(R.string.egp));
            daily.setTextColor(getResources().getColor(r.dailyCents > 0 ? R.color.ink_text : R.color.muted));
        }
        if (line != null) {
            line.setText(getString(R.string.enough_today) + " · "
                    + Fmt.count(this, R.string.enough_days_fmt, Integer.valueOf(r.daysLeft)));
        }
        if (pace != null) {
            int text;
            int color;
            if (SpendToday.OVER.equals(r.pace)) {
                text = R.string.pace_over;
                color = R.color.warning_text;
            } else if (SpendToday.TIGHT.equals(r.pace)) {
                text = R.string.pace_tight;
                color = R.color.accent;
            } else {
                text = R.string.pace_calm;
                color = R.color.muted;
            }
            pace.setText(text);
            pace.setBackgroundResource(SpendToday.OVER.equals(r.pace)
                    ? R.drawable.bg_money_warning : R.drawable.bg_pill_soft);
            MoneyColor.set(pace, color);
        }
        if (note != null) {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("d MMM",
                    new java.util.Locale("ar", "EG"));
            String span = getString(R.string.enough_period_fmt,
                    fmt.format(new java.util.Date(r.periodStartMs)),
                    fmt.format(new java.util.Date(r.periodEndMs)));
            if (r.leftCents < 0) {
                span = getString(R.string.enough_over_fmt, Fmt.money(-r.leftCents)) + " · " + span;
            }
            note.setText(span);
        }
        card.setVisibility(View.VISIBLE);
    }

    /** A square provider icon cut into a circle, so a row of them stacks the way his does. */
    private android.graphics.drawable.Drawable circleLogo(int res, int sizePx) {
        android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeResource(getResources(), res);
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(
                Math.max(sizePx, 1), Math.max(sizePx, 1), android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(out);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.BitmapShader shader = new android.graphics.BitmapShader(src,
                android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        float scale = (float) out.getWidth() / (float) Math.min(src.getWidth(), src.getHeight());
        m.setScale(scale, scale);
        shader.setLocalMatrix(m);
        paint.setShader(shader);
        canvas.drawCircle(out.getWidth() / 2f, out.getHeight() / 2f, out.getWidth() / 2f, paint);
        return new android.graphics.drawable.BitmapDrawable(getResources(), out);
    }

    /** أنفقت هذا الأسبوع: what left the accounts since Saturday, and over how many معاملات. */
    private void renderWeekCard() {
        LinearLayout card = (LinearLayout) findViewById(R.id.week_card);
        if (card == null) {
            return;
        }
        Calendar from = Calendar.getInstance();
        int dow = from.get(Calendar.DAY_OF_WEEK);
        int back = dow == Calendar.SATURDAY ? 0 : dow;
        from.add(Calendar.DAY_OF_MONTH, -back);
        from.set(Calendar.HOUR_OF_DAY, 0);
        from.set(Calendar.MINUTE, 0);
        from.set(Calendar.SECOND, 0);
        from.set(Calendar.MILLISECOND, 0);
        long spent = db.sumSince(from.getTimeInMillis(), "out");
        int n = db.countSince(from.getTimeInMillis(), "out");
        TextView amount = (TextView) findViewById(R.id.week_amount);
        TextView cnt = (TextView) findViewById(R.id.week_count);
        if (amount != null) {
            amount.setText(Fmt.money(spent) + " " + getString(R.string.egp));
        }
        if (cnt != null) {
            cnt.setText(Fmt.count(this, R.string.week_count_fmt, Integer.valueOf(n)));
        }
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TransactionsActivity.class));
            }
        });
        card.setVisibility(View.VISIBLE);
    }

    /** The credit card whose statement lands first, and what it carries. */
    private void renderCycleCard() {
        LinearLayout card = (LinearLayout) findViewById(R.id.cycle_card);
        if (card == null) {
            return;
        }
        final Calendar today = Calendar.getInstance();
        List<Card> cards = db.cards();
        Card pick = null;
        for (int i = 0; i < cards.size(); i++) {
            Card k = cards.get(i);
            if (pick == null
                    || Cards.nextClosing(k, today).getTimeInMillis() < Cards.nextClosing(pick, today).getTimeInMillis()) {
                pick = k;
            }
        }
        if (pick == null) {
            card.setVisibility(View.GONE);
            return;
        }
        List<Installment> onCard = db.installments(pick.id);
        Calendar closing = Cards.nextClosing(pick, today);
        Calendar due = Cards.dueFor(pick, closing);
        long onStatement = Cards.statementAmount(onCard, closing, today);
        long left = Cards.available(pick, Cards.outstanding(onCard, today));

        TextView name = (TextView) findViewById(R.id.cycle_name);
        TextView chip = (TextView) findViewById(R.id.cycle_chip);
        TextView inst = (TextView) findViewById(R.id.cycle_inst);
        TextView dates = (TextView) findViewById(R.id.cycle_dates);
        TextView avail = (TextView) findViewById(R.id.cycle_avail);

        name.setText(pick.name);
        Fonts.markBold(name);
        ImageView cardLogo = (ImageView) findViewById(R.id.cycle_logo);
        if (cardLogo != null) {
            String provider = "";
            List<Account> held = db.accountsFull();
            for (int i = 0; i < held.size(); i++) {
                Account a = held.get(i);
                if (a.isCredit() && a.limitCents == pick.limitCents) {
                    provider = a.provider;
                    break;
                }
            }
            Providers.Provider pr = Providers.bySlug(provider);
            int res = pr == null ? 0 : pr.logoRes(this);
            if (res != 0) {
                cardLogo.setImageResource(res);
                cardLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            }
        }
        TextView mask = (TextView) findViewById(R.id.cycle_mask);
        if (mask != null) {
            String digits = Cards.maskOf(db, pick);
            mask.setText(digits == null || digits.length() == 0 ? "" : "\u2022\u2022\u2022\u2022 " + digits);
            mask.setTextDirection(View.TEXT_DIRECTION_LTR);
        }
        int daysToDue = daysBetween(today, due);
        chip.setText(daysToDue <= 0 ? getString(R.string.inst_card_due_today) : daysLeftText(daysToDue));
        BankCardStatement bankStatement = db.cardStatement(pick, Cards.lastClosing(pick, today));
        inst.setText(bankStatement == null ? getString(R.string.cycle_card_inst, Fmt.money(onStatement))
                : getString(R.string.card_statement_amounts, Fmt.money(bankStatement.total),
                        Fmt.money(bankStatement.minimum), bankStatement.shownDate()));
        dates.setText(getString(R.string.cycle_card_dates, fmtDay(closing), fmtDay(due)));
        avail.setText(getString(R.string.cycle_card_avail, Fmt.money(left)));
        card.setVisibility(View.VISIBLE);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CycleActivity.class));
            }
        });
    }

    /** The nearest unfinished installment, with how far in he is and what is left. */
    private void renderInstallmentCard() {
        LinearLayout card = (LinearLayout) findViewById(R.id.inst_card);
        if (card == null) {
            return;
        }
        final Calendar today = Calendar.getInstance();
        List<Installment> all = db.allInstallments();
        final Installment pick;
        Installment found = null;
        for (int i = 0; i < all.size(); i++) {
            Installment in = all.get(i);
            if (Cards.paidCount(in, today) >= in.payments) {
                continue;
            }
            if (found == null
                    || Cards.nextDue(in, today).getTimeInMillis() < Cards.nextDue(found, today).getTimeInMillis()) {
                found = in;
            }
        }
        pick = found;
        if (pick == null) {
            card.setVisibility(View.GONE);
            return;
        }
        int paid = Cards.paidCount(pick, today);
        long monthly = Cards.monthly(pick);
        long left = pick.remainingCents >= 0 ? pick.remainingCents : Cards.remaining(pick, today);

        TextView name = (TextView) findViewById(R.id.inst_name);
        TextView count = (TextView) findViewById(R.id.inst_count);
        TextView monthlyLine = (TextView) findViewById(R.id.inst_monthly);
        TextView dueLine = (TextView) findViewById(R.id.inst_due);
        ProgressBar bar = (ProgressBar) findViewById(R.id.inst_progress);

        name.setText(pick.name);
        Fonts.markBold(name);
        count.setText(Fmt.count(this, R.string.inst_card_count,
                Integer.valueOf(paid), Integer.valueOf(pick.payments)));
        monthlyLine.setText(getString(R.string.inst_card_monthly,
                Fmt.money(monthly), Fmt.money(left)));
        Calendar due = Cards.nextDue(pick, today);
        int daysToDue = daysBetween(today, due);
        if (daysToDue <= 0) {
            dueLine.setText(getString(R.string.inst_card_due_today));
        } else {
            dueLine.setText(getString(R.string.inst_card_due_head, fmtDay(due)) + " \u00B7 "
                    + daysLeftText(daysToDue));
        }
        if (bar != null) {
            bar.setMax(Math.max(1, pick.payments));
            bar.setProgress(Math.min(paid, pick.payments));
        }
        card.setVisibility(View.VISIBLE);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, InstallmentsActivity.class));
            }
        });
        View record = findViewById(R.id.btn_inst_record);
        if (record != null) {
            record.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    recordInstallment(pick);
                }
            });
        }
    }

    /** Arabic counts the days differently at 1, 2, 3-10 and 11+, so the plural carries the wording. */
    private String daysLeftText(int days) {
        return Fmt.countPlural(this, R.plurals.days_left, days, Integer.valueOf(days));
    }

    private int daysBetween(Calendar from, Calendar to) {
        Calendar a = (Calendar) from.clone();
        Calendar b = (Calendar) to.clone();
        a.set(Calendar.HOUR_OF_DAY, 0);
        a.set(Calendar.MINUTE, 0);
        a.set(Calendar.SECOND, 0);
        a.set(Calendar.MILLISECOND, 0);
        b.set(Calendar.HOUR_OF_DAY, 0);
        b.set(Calendar.MINUTE, 0);
        b.set(Calendar.SECOND, 0);
        b.set(Calendar.MILLISECOND, 0);
        return (int) Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0);
    }

    private String fmtDay(Calendar c) {
        SimpleDateFormat f = new SimpleDateFormat("d MMMM", new Locale("ar"));
        return f.format(c.getTime());
    }

    /** Same accounting as the installments screen: one expense, tied to that month's due date. */
    private void recordInstallment(Installment in) {
        Calendar today = Calendar.getInstance();
        int paid = Cards.paidCount(in, today);
        if (paid >= in.payments) {
            return;
        }
        Calendar due = Cards.nextDue(in, today);
        long amount = paid == in.payments - 1 ? Cards.lastPayment(in) : Cards.monthly(in);
        Card card = db.card(in.cardId);
        Expense e = new Expense();
        e.amountCents = amount;
        e.category = in.category == null || in.category.length() == 0
                ? getString(R.string.installment_category) : in.category;
        e.method = getString(R.string.method_credit);
        e.note = (card == null ? "" : card.name + " \u00B7 ") + in.name;
        e.createdAt = System.currentTimeMillis();
        e.source = "installment";
        e.direction = "out";
        long expenseId = db.insertExpense(e);
        db.insertCharge(in.id, due.getTimeInMillis(), expenseId);
        Toast.makeText(this, getString(R.string.payment_recorded), Toast.LENGTH_SHORT).show();
        refresh();
    }

    private long[] monthBounds() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long startToday = c.getTimeInMillis();
        // His cycle, not the calendar month: it turns over on his payday.
        long startMonth = db.cycleBounds()[0];
        return new long[]{startToday, startMonth};
    }

    /** The reconciliation card: the difference is information, never something we fix silently. */
    private void renderGap() {
        View card = findViewById(R.id.gap_card);
        if (card == null) {
            return;
        }
        final java.util.List<BalanceCheck> open = db.balanceChecks(true);
        if (open.isEmpty()) {
            card.setVisibility(View.GONE);
            return;
        }
        final BalanceCheck b = open.get(0);
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.gap_text)).setText(
                getString(R.string.gap_text, Fmt.money(Math.abs(b.gapCents))));
        findViewById(R.id.gap_see).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, TransactionsActivity.class);
                i.putExtra(TransactionsActivity.EXTRA_SINCE, db.lastMatchingCheckAt(b.accountId));
                startActivity(i);
            }
        });
        findViewById(R.id.gap_adopt).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmAdopt(b);
            }
        });
    }

    private void confirmAdopt(final BalanceCheck b) {
        final Account a = db.account(b.accountId);
        if (a == null) {
            return;
        }
        Dialogs.ThemedBuilder dlg = new Dialogs.ThemedBuilder(this);
        dlg.setTitle(R.string.gap_adopt);
        dlg.setMessage(getString(R.string.gap_adopt_confirm, Fmt.money(b.smsCents),
                Fmt.money(Math.abs(b.gapCents))));
        dlg.setNegativeButton(R.string.cancel, null);
        dlg.setPositiveButton(R.string.gap_adopt, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                db.setBalance(b.accountId, b.smsCents);
                Expense adj = new Expense();
                adj.amountCents = Math.abs(b.gapCents);
                adj.category = getString(R.string.cat_reconcile_name);
                adj.method = methods[1];
                adj.note = getString(R.string.gap_adjust_note, a.name);
                adj.direction = b.gapCents > 0 ? "out" : "in";
                adj.createdAt = System.currentTimeMillis();
                adj.source = "adjust";
                db.insertExpense(adj);
                db.resolveBalanceCheck(b.id);
                toast(getString(R.string.saved_ok));
                refresh();
            }
        });
        dlg.show();
    }

    /** The masked number arrives with the SMS, so he never types it. */
    private void offerAttach(final String mask) {
        final java.util.List<Account> accounts = db.accountsFull();
        final java.util.List<String> names = new ArrayList<String>();
        for (int i = 0; i < accounts.size(); i++) {
            names.add(accounts.get(i).name);
        }
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.attach_title);
        b.setMessage(getString(R.string.attach_body, mask));
        b.setNegativeButton(R.string.cancel, null);
        if (!names.isEmpty()) {
            b.setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    db.attachMask(accounts.get(which).id, mask);
                    toast(getString(R.string.saved_ok));
                    refresh();
                }
            });
        }
        b.setNeutralButton(R.string.attach_new, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Account a = new Account();
                a.name = mask;
                a.mask = mask;
                db.saveAccount(a);
                toast(getString(R.string.saved_ok));
                refresh();
            }
        });
        b.show();
    }

    /**
     * The assistant surface: one summary of the month, handed to WhatsApp so he lands in the
     * assistant chat with it already typed. No network call from the app itself.
     */
    private void showAura() {
        final String text = AuraSummary.monthText(this, db);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.aura_sheet_title);
        b.setMessage(text);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.aura_ask, new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface d, int which) {
                shareAura(text);
            }
        });
        b.show();
    }

    private void shareAura(String text) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        send.setPackage("com.whatsapp");
        try {
            startActivity(send);
        } catch (Exception e) {
            Intent any = new Intent(Intent.ACTION_SEND);
            any.setType("text/plain");
            any.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(any, getString(R.string.aura_ask)));
        }
    }

    /** A fee between the two bank messages: shown to him, never hidden and never guessed past. */
    private static final long PAIR_FEE_TOLERANCE_CENTS = 2500L;

    private void refresh() {
        if (db == null || adapter == null) {
            return;
        }
        long[] b = monthBounds();
        List<Expense> month = db.expensesSince(b[1]);
        List<Expense> today = new ArrayList<Expense>();
        Map<String, Long> byDay = new LinkedHashMap<String, Long>();
        long todaySum = 0L;
        for (int i = 0; i < month.size(); i++) {
            Expense e = month.get(i);
            boolean income = "in".equals(e.direction);
            if (e.isTransfer && e.internal && "in".equals(e.direction)) {
                // The second side of a linked pair: shown once, on the side the money left.
                continue;
            }
            if (e.createdAt >= b[0]) {
                today.add(e);
                if ("refund".equals(e.kind)) todaySum -= e.amountCents;
                if (!income && !e.isMovement()) {
                    todaySum += e.amountCents;
                }
            }
            if (!income && !e.isMovement()) {
                String key = dayKey(e.createdAt);
                Long v = byDay.get(key);
                byDay.put(key, Long.valueOf((v == null ? 0L : v.longValue()) + e.amountCents));
            }
        }
        Map<String, Long> byCategory = new LinkedHashMap<String, Long>();
        for (int i = 0; i < month.size(); i++) {
            Expense e = month.get(i);
            if ("in".equals(e.direction) || e.isMovement()) {
                continue;
            }
            for (Map.Entry<String, Long> part : e.allocations().entrySet()) {
                String cat = TextUtils.isEmpty(part.getKey()) ? getString(R.string.other_label) : part.getKey();
                byCategory.merge(cat, part.getValue(), Long::sum);
            }
        }
        long monthOut = db.sumSince(b[1], "out");
        int entries = 0;
        for (int i = 0; i < month.size(); i++) {
            Expense e = month.get(i);
            if (!e.isMovement()) {
                entries++;
            }
        }
        long monthIn = db.sumSince(b[1], "in");

        long[] safe = db.cycleSafeToSpend();
        // The hero answers "how much did I spend today", so it counts today's spending;
        // what is still safe to spend belongs in the one calm line under it.
        if (shownTodaySum < 0 || shownTodaySum == todaySum || Fmt.hideAmounts) {
            todayTotal.setText(Fmt.money(todaySum));
        } else {
            animateTodayTotal(shownTodaySum, todaySum);
        }
        shownTodaySum = todaySum;
        // المصروف/الدخل/الصافي and أكبر بند now live inside the mix card, so the cards that
        // repeated them step out of the way and the header gets shorter.
        View numbersCard = findViewById(R.id.numbers_card);
        if (numbersCard != null) {
            numbersCard.setVisibility(View.GONE);
        }
        View auraCard = findViewById(R.id.aura_card);
        if (auraCard != null) {
            auraCard.setVisibility(View.GONE);
        }
        // The stats card (عدد الحركات/متوسط اليوم/أكبر يوم/المعدل/المتوقع) moves to التقارير:
        // home already says المصروف/الدخل/الصافي and أكبر بند, so this repeated the same story
        // right before the list he opens the app for.
        // The list here is a preview; عرض الكل and the header open the full history.
        View.OnClickListener openAll = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TransactionsActivity.class));
            }
        };
        View txAll = findViewById(R.id.tx_all);
        if (txAll != null) {
            txAll.setOnClickListener(openAll);
        }
        View sectionTitle = findViewById(R.id.section_title);
        if (sectionTitle != null) {
            sectionTitle.setOnClickListener(openAll);
        }
        View statsCard = findViewById(R.id.month_stats);
        if (statsCard != null) {
            statsCard.setVisibility(View.GONE);
        }
        renderAccountsRow();
        renderEnoughCard();
        renderWeekCard();
        renderCycleCard();
        renderInstallmentCard();
        TextView safeLine = (TextView) findViewById(R.id.safe_line);
        if (safeLine != null) {
            int daysLeft = Long.valueOf(safe[2]).intValue();
            if (safe[0] < 0L) {
                // A cycle he has already overspent: say it plainly rather than show a minus.
                safeLine.setText(getString(R.string.safe_line_over, Fmt.money(-safe[0]), daysLeftText(daysLeft)));
                MoneyColor.set(safeLine, R.color.warning_text);
            } else {
                safeLine.setText(getString(R.string.safe_line_fmt, Fmt.money(safe[0]), daysLeftText(daysLeft)));
                MoneyColor.set(safeLine, R.color.muted);
            }
        }
        monthTotal.setText(Fmt.money(monthOut) + " " + getString(R.string.egp));
        monthIncome.setText(Fmt.money(monthIn) + " " + getString(R.string.egp));
        monthLeft.setText(Fmt.money(monthIn - monthOut) + " " + getString(R.string.egp));
        String topCat = null;
        long topCents = 0L;
        for (java.util.Map.Entry<String, Long> en : byCategory.entrySet()) {
            if (en.getValue() != null && en.getValue().longValue() > topCents) {
                topCents = en.getValue().longValue();
                topCat = en.getKey();
            }
        }
        TextView mixBiggest = (TextView) findViewById(R.id.mix_biggest);
        if (mixBiggest != null) {
            if (topCat == null) {
                mixBiggest.setVisibility(View.GONE);
            } else {
                mixBiggest.setText(getString(R.string.mix_biggest_fmt, topCat, Fmt.money(topCents)));
            }
        }
        TextView mixNumbers = (TextView) findViewById(R.id.mix_numbers);
        if (mixNumbers != null) {
            mixNumbers.setText(getString(R.string.mix_numbers_fmt,
                    Fmt.money(monthOut), Fmt.money(monthIn), Fmt.money(monthIn - monthOut)));
        }
        // The three figures as one row with their own icons, the way أورا lays them out.
        TextView figOut = (TextView) findViewById(R.id.fig_out);
        if (figOut != null) {
            figOut.setText(Fmt.money(monthOut));
        }
        TextView figIn = (TextView) findViewById(R.id.fig_in);
        if (figIn != null) {
            figIn.setText(Fmt.money(monthIn));
        }
        TextView figNet = (TextView) findViewById(R.id.fig_net);
        if (figNet != null) {
            figNet.setText("\u200E" + Fmt.money(monthIn - monthOut));
        }
        TextView monthChip = (TextView) findViewById(R.id.month_chip);
        if (monthChip != null) {
            // The pill names the period the hero counts, so it reads the same bounds the hero
            // and the «أموالك تكفيك الشهر» card use. It used to print today to the end of the
            // period, which made the same screen name two different periods.
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d MMM", new java.util.Locale("ar"));
            long[] span = db.cycleBounds();
            // The bounds end at the first instant of the next period, so the last day he is
            // actually counting is the one before it. Printed raw, the pill named a day that
            // belongs to the next period and read one day later than the card under it.
            monthChip.setText(f.format(new java.util.Date(span[0])) + " \u2013 "
                    + f.format(new java.util.Date(span[1] - 1L)) + " \u2304");
        }
        renderMix(byCategory, monthOut);
        renderForecast(monthOut);
        renderGap();
        TextView auraLine = (TextView) findViewById(R.id.aura_line);
        if (auraLine != null) {
            auraLine.setText(AuraSummary.cachedLine(this, db));
        }

        long biggest = 0L;
        for (Long v : byDay.values()) {
            if (v != null && v.longValue() > biggest) {
                biggest = v.longValue();
            }
        }
        Calendar now = Calendar.getInstance();
        int dom = Math.max(1, now.get(Calendar.DAY_OF_MONTH));
        if (statBiggest != null) {
            statBiggest.setText(Fmt.money(biggest));
            statAvg.setText(Fmt.money(monthOut / dom));
            statIncome.setText(Fmt.digits(String.valueOf(entries)));
        }
        renderEssentialSplit(b[1]);

        // The list here is a preview of the latest few entries, not the whole month:
        // a long list pushed everything below it out of reach. عرض الكل opens the full history.
        adapter.clear();
        int shown = Math.min(month.size(), HOME_LIST_LIMIT);
        for (int i = 0; i < shown; i++) {
            adapter.add(month.get(i));
        }
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(month.isEmpty() ? View.VISIBLE : View.GONE);

        renderPending(db.pendingList());
        if (animateNextRow) {
            animateNextRow = false;
            playAddMotion();
        }
    }

    /** How much of the month is things he cannot cut against things he can. */
    private void renderEssentialSplit(long since) {
        if (essentialSplit == null) {
            return;
        }
        long[] split = db.essentialSplit(since);
        long total = split[0] + split[1];
        if (total <= 0) {
            essentialSplit.setVisibility(View.GONE);
            return;
        }
        int essentialPct = Math.round(split[0] * 100f / total);
        int discretionaryPct = 100 - essentialPct;
        essentialSplit.setVisibility(View.VISIBLE);
        essentialSplit.setText(getString(R.string.essential_split_line,
                Fmt.digits(String.valueOf(essentialPct)), Fmt.money(split[0]),
                Fmt.digits(String.valueOf(discretionaryPct)), Fmt.money(split[1])));
    }

    private static String dayKey(long at) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        return c.get(Calendar.YEAR) + "-" + c.get(Calendar.DAY_OF_YEAR);
    }

    /** Daily pace so far this month, and where the month lands if it keeps up. */
    private void renderForecast(long monthOut) {
        if (forecastLine == null) {
            return;
        }
        Calendar now = Calendar.getInstance();
        int dayOfMonth = now.get(Calendar.DAY_OF_MONTH);
        int daysInMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH);
        if (monthOut <= 0 || dayOfMonth <= 0) {
            forecastLine.setVisibility(View.GONE);
            return;
        }
        long daily = monthOut / dayOfMonth;
        long projected = daily * daysInMonth;
        forecastLine.setVisibility(View.VISIBLE);
        forecastLine.setText(getString(R.string.forecast_daily) + " "
                + Fmt.money(daily) + " " + getString(R.string.egp)
                + "  ·  " + getString(R.string.forecast_month) + " "
                + Fmt.money(projected) + " " + getString(R.string.egp));
    }

    /** One measure, one colour: what went out this month against what came in. */
    /** The month in one bar: the biggest categories, then everything else as تانية. */
    private void renderMix(Map<String, Long> byCategory, long total) {
        if (mixBar == null) {
            return;
        }
        mixBar.removeAllViews();
        mixLegend.removeAllViews();
        if (mixTotal != null) {
            mixTotal.setText(Fmt.money(total) + " " + getString(R.string.egp));
        }
        if (total <= 0 || byCategory.isEmpty()) {
            // A quiet month keeps the same shape as a busy one: an empty track, no segments.
            mixBar.setVisibility(View.VISIBLE);
            return;
        }
        mixBar.setVisibility(View.VISIBLE);

        List<Map.Entry<String, Long>> rows = new ArrayList<Map.Entry<String, Long>>(byCategory.entrySet());
        java.util.Collections.sort(rows, new java.util.Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return b.getValue().compareTo(a.getValue());
            }
        });
        List<String> names = new ArrayList<String>();
        List<Long> sums = new ArrayList<Long>();
        long other = 0L;
        for (int i = 0; i < rows.size(); i++) {
            if (i < 3) {
                names.add(rows.get(i).getKey());
                sums.add(rows.get(i).getValue());
            } else {
                other += rows.get(i).getValue().longValue();
            }
        }
        if (other > 0L) {
            names.add(getString(R.string.other_label));
            sums.add(Long.valueOf(other));
        }

        android.text.SpannableStringBuilder legend = new android.text.SpannableStringBuilder();
        for (int i = 0; i < names.size(); i++) {
            int color = colorForCategory(names.get(i), i);
            float share = (float) sums.get(i).longValue() / (float) total;
            View seg = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.RECTANGLE);
            d.setColor(color);
            seg.setBackground(d);
            mixBar.addView(seg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(share, 0.02f)));

            int start = legend.length();
            legend.append("\u25CF\u00A0");
            legend.setSpan(new android.text.style.ForegroundColorSpan(color), start, start + 1,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            // Non-breaking spaces keep "تانية 12%" in one piece, so a legend that has to wrap
            // moves a whole item to the next line instead of leaving a bare "12" behind.
            legend.append(names.get(i)).append("\u00A0")
                    .append(Fmt.digits(String.valueOf(Math.round(share * 100f)))).append("%");
            if (i < names.size() - 1) {
                legend.append("     ");
            }
        }
        TextView tv = new TextView(this);
        tv.setText(legend);
        tv.setTextSize(12);
        tv.setTextColor(getResources().getColor(R.color.muted));
        tv.setLineSpacing(dp(6), 1f);
        mixLegend.addView(tv);
    }

    private int colorForCategory(String name, int fallback) {
        Cat c = catByName.get(name);
        if (c != null && c.color != 0) {
            return c.color;
        }
        return PALETTE[fallback % PALETTE.length];
    }

    private void renderPending(List<PendingExpense> items) {
        pendingContainer.removeAllViews();
        if (items == null || items.isEmpty()) {
            pendingCard.setVisibility(View.GONE);
            return;
        }
        pendingCard.setVisibility(View.VISIBLE);
        List<SettlementPair> pairs = SettlementPair.find(db, items);
        for (SettlementPair pair : pairs) Ui.add(pendingContainer, pair.row(this, db, this::refresh), 6);
        for (int i = 0; i < items.size(); i++) {
            final PendingExpense p = items.get(i);
            if (SettlementPair.contains(pairs, p.id)) continue;
            if (p.isOwnWalletCredit()) {
                Ui.add(pendingContainer, OwnWalletCreditReview.row(this, db, p, this::refresh), 6);
                continue;
            }
            if (p.isWalletBalance()) {
                Ui.add(pendingContainer, WalletBalanceReview.row(this, db, p, this::refresh), 6);
                continue;
            }
            if (p.isConversion()) {
                Ui.add(pendingContainer, InstallmentConversion.row(this, db, p, this::refresh), 6);
                continue;
            }
            View row = LayoutInflater.from(this).inflate(R.layout.row_pending, pendingContainer, false);
            TextView amount = (TextView) row.findViewById(R.id.p_amount);
            TextView sub = (TextView) row.findViewById(R.id.p_sub);
            amount.setText(Fmt.money(p.amountCents) + " " + getString(R.string.egp));
            Account ownedDestination = db.ownedWalletDestination(p);
            MoneyColor.set(amount, ownedDestination == null ? MoneyColor.role(p) : R.color.ink_text);

            // The line is laid out left to right and read right to left, so it is built from the
            // last thing he reads to the first: the merchant ends up on the right where his eye
            // starts, then the card it came off, then what it was for, then the small print.
            //
            // The direction is pinned to left to right on purpose. Left to the text itself, the
            // line takes its direction from whichever script comes first, so a Latin merchant name
            // and an Arabic one ordered the line differently. With the direction pinned, the order
            // is the order below whatever the names are written in.
            java.util.List<String> parts = new java.util.ArrayList<String>();
            if (p.kind != null && p.kind.length() > 0 && p.patternLabel.length() > 0) {
                parts.add(p.patternLabel);
            }
            if (p.wallet.length() > 0) {
                parts.add(p.wallet);
            }
            if (p.reference.length() > 0) {
                parts.add("مرجع " + p.reference);
            }
            if (p.hasAccountBalance()) {
                parts.add("الرصيد " + Fmt.money(p.balanceCents));
            }
            if (p.availableLimitCents > 0) {
                parts.add(getString(R.string.limit_available) + " " + Fmt.money(p.availableLimitCents));
            }
            String what;
            if ("card_payment".equals(p.kind)) {
                what = getString(R.string.kind_card_payment);
            } else {
                what = p.needsCategory || p.category.length() == 0
                        ? getString(R.string.pending_pick_category) : p.category;
            }
            if (p.subcategory.length() > 0) {
                what = what + " / " + p.subcategory;
            }
            parts.add(what);
            // The bank and its last four digits are one unit with no bullet between them, so they
            // cannot be read as two separate facts.
            if (p.sender.length() > 0 && p.cardLast4.length() > 0) {
                parts.add(p.sender + " ••" + p.cardLast4);
            } else if (p.sender.length() > 0) {
                parts.add(p.sender);
            } else if (p.cardLast4.length() > 0) {
                parts.add("••" + p.cardLast4);
            }
            String who = p.payee.length() > 0 ? p.payee : p.merchant;
            if (who.length() > 0) {
                parts.add(who);
            }
            if (ownedDestination != null) parts.add("تحويل لمحفظتك · " + ownedDestination.name);
            if (p.isOwnWalletCredit()) parts.add("تحويل بين حساباتك");
            if (p.feeCents > 0) parts.add("رسوم " + Fmt.money(p.feeCents) + " ج.م");
            sub.setText(android.text.TextUtils.join(" • ", parts));

            Fonts.markBold((TextView) row.findViewById(R.id.p_amount));
            Fonts.apply(row);
            row.findViewById(R.id.p_add).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (p.requiresPostingRule()) {
                        Ui.toast(MainActivity.this, p.postingHoldLabel());
                        return;
                    }
                    if (p.requiresCreditNature()) {
                        CreditNature.choose(MainActivity.this, nature -> confirmPending(p, nature));
                        return;
                    }
                    if (p.needsCategory || TextUtils.isEmpty(p.category)) {
                        pickCategoryThenConfirm(p);
                        return;
                    }
                    confirmPending(p);
                }
            });
            row.findViewById(R.id.p_ignore).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    db.deletePending(p.id);
                    refresh();
                }
            });
            pendingContainer.addView(row);
            if (asksCardPayment(p)) {
                pendingContainer.addView(cardPaymentAsk(p));
            }
        }
    }

    /** Debits already answered no, so the question does not come back for the same row. */
    private static final java.util.Set<Long> CARD_ASK_HIDDEN = new java.util.HashSet<Long>();

    /** A debit that reads like a card settlement: ask him, never assume it. */
    private boolean asksCardPayment(PendingExpense p) {
        if (!"out".equals(p.direction) || "card_payment".equals(p.kind)) {
            return false;
        }
        if (CARD_ASK_HIDDEN.contains(Long.valueOf(p.id))) {
            return false;
        }
        String b = p.rawBody == null ? "" : p.rawBody.toLowerCase();
        return b.contains("سداد") || b.contains("دفع بطاقة") || b.contains("card payment")
                || b.contains("تم دفع") || b.contains("دفع كارت");
    }

    private View cardPaymentAsk(final PendingExpense p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.setPadding(dp(4), dp(2), dp(4), dp(10));
        TextView q = new TextView(this);
        q.setText("ده دفع لكارت الائتمان؟");
        q.setTextSize(12);
        q.setTextColor(getResources().getColor(R.color.muted));
        box.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView yes = Ui.ghost(this, "أيوه", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                db.setPendingKind(p.id, "card_payment");
                refresh();
            }
        });
        TextView no = Ui.ghost(this, "لأ", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CARD_ASK_HIDDEN.add(Long.valueOf(p.id));
                refresh();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(6));
        box.addView(yes, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.setMarginStart(dp(6));
        box.addView(no, lp2);
        return box;
    }

    /** An aggregator charge says nothing about what he bought, so he chooses once and we remember. */
    private void pickCategoryThenConfirm(final PendingExpense p) {
        final java.util.List<Cat> cats = db.categories("expense");
        final java.util.List<String> names = new ArrayList<String>();
        for (int i = 0; i < cats.size(); i++) {
            names.add(cats.get(i).name);
        }
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.pending_pick_category);
        b.setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                p.category = names.get(which);
                if (p.merchant != null && p.merchant.length() > 0) {
                    db.rememberMerchant(p.merchant, p.category);
                }
                confirmPending(p);
            }
        });
        b.setNegativeButton(R.string.cancel, null);
        b.show();
    }

    private void confirmPending(PendingExpense p) { confirmPending(p, null); }

    private void confirmPending(PendingExpense p, CreditNature nature) {
        if (db.ownedWalletDestination(p) != null) {
            if (db.confirmOwnedWallet(p) == null) Ui.toast(this, "راجع ربط المحفظة الأول.");
            else { toast(getString(R.string.confirm_added)); refresh(); }
            return;
        }
        if (p.kind.startsWith("vodafone_wallet_") && db.smsAccount(p) == null) {
            Ui.toast(this, "راجع ربط المحفظة الأول.");
            return;
        }
        if (p.isAtm()) {
            if (db.confirmAtm(p) == null) Ui.toast(this, "اربط حساب البنك وتأكد إن فيه حساب نقدي واحد.");
            else { toast(getString(R.string.confirm_added)); refresh(); }
            return;
        }
        if (p.requiresPostingRule()) {
            Ui.toast(this, p.postingHoldLabel());
            return;
        }
        Expense e = new Expense();
        e.amountCents = p.amountCents;
        boolean transfer = "transfer".equals(p.kind);
        e.category = transfer ? getString(R.string.cat_transfer_name)
                : (TextUtils.isEmpty(p.category) ? defaultCategory() : p.category);
        e.method = TextUtils.isEmpty(p.method) ? methods[1] : p.method;
        e.note = p.payee.length() > 0 ? p.payee : p.merchant;
        if ("in".equals(p.direction)) {
            e.direction = "in";
        }
        e.createdAt = p.happenedAt > 0 ? p.happenedAt : p.receivedAt;
        e.source = "sms";
        e.isTransfer = transfer || "card_payment".equals(p.kind);
        e.kind = p.kind;
        e.accountMask = p.account == null ? "" : p.account;
        Account linkedAccount = db.smsAccount(p);
        e.accountId = linkedAccount == null ? 0 : linkedAccount.id;
        if (linkedAccount != null) e.accountMask = linkedAccount.mask;
        if (!db.recordPending(p, e, nature)) return;
        if (nature == null && !e.isTransfer && p.merchant != null && p.merchant.length() > 0) {
            db.rememberMerchant(p.merchant, e.category);
        }
        if (p.account.length() > 0 && linkedAccount == null) {
            offerAttach(p.account);
        }
        toast(getString(R.string.confirm_added));
        offerPairLink(e);
        refresh();
        if (list != null) {
            list.setSelection(0);
        }
    }

    /** Two sides of one move: suggested, never merged behind his back. */
    private void offerPairLink(final Expense e) {
        if (e == null || !e.isTransfer) {
            return;
        }
        final java.util.List<Expense> cands = db.transferCandidates(e,
                48L * 3600000L, PAIR_FEE_TOLERANCE_CENTS);
        if (cands.isEmpty()) {
            return;
        }
        final Expense other = cands.get(0);
        Account mine = db.accountByMask(e.accountMask);
        Account theirs = db.accountByMask(other.accountMask);
        String from = mine == null ? e.accountMask : mine.name;
        String to = theirs == null ? other.accountMask : theirs.name;
        if ("in".equals(e.direction)) {
            String swap = from;
            from = to;
            to = swap;
        }
        long fee = Math.abs(e.amountCents - other.amountCents);
        String body = getString(R.string.pair_body, Fmt.money(e.amountCents), from, to);
        if (fee > 0) {
            body = body + "\n" + getString(R.string.pair_fee_note, Fmt.money(fee));
        }
        new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.pair_title)
                .setMessage(body)
                .setNegativeButton(R.string.pair_keep, null)
                .setPositiveButton(R.string.pair_link, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.linkPair(e.id, other.id);
                        toast(getString(R.string.pair_linked));
                        refresh();
                    }
                })
                .show();
    }

    private void showMerchantRules() {
        final java.util.List<String[]> rules = db.merchantRules();
        if (rules.isEmpty()) {
            new Dialogs.ThemedBuilder(this)
                    .setTitle(R.string.menu_merchant_rules)
                    .setMessage(R.string.merchant_rules_empty)
                    .setPositiveButton(R.string.cancel, null)
                    .show();
            return;
        }
        String[] labels = new String[rules.size()];
        for (int i = 0; i < rules.size(); i++) {
            labels[i] = rules.get(i)[0] + " → " + rules.get(i)[1];
        }
        new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.menu_merchant_rules)
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final String merchant = rules.get(which)[0];
                        new Dialogs.ThemedBuilder(MainActivity.this, true)
                                .setTitle(R.string.merchant_rule_delete)
                                .setMessage(merchant)
                                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d2, int w) {
                                        db.deleteMerchantRule(merchant);
                                        refresh();
                                    }
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void addManual() {
        long cents = Fmt.parseCents(amountInput.getText().toString());
        if (cents <= 0) {
            toast(getString(R.string.bad_amount));
            return;
        }
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = cats.isEmpty() ? defaultCategory()
                : cats.get(Math.min(selectedCategory, cats.size() - 1)).name;
        e.method = methods[selectedMethod];
        e.note = noteInput.getText().toString().trim();
        e.createdAt = System.currentTimeMillis();
        e.source = "manual";
        e.direction = direction;
        db.insertExpense(e);
        animateNextRow = true;

        amountInput.setText("");
        noteInput.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(amountInput.getWindowToken(), 0);
        }
        refresh();
        if (list != null) {
            list.setSelection(0);
        }
    }

    private void confirmDelete(final Expense e) {
        if (e == null) {
            return;
        }
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.delete_title)
                .setMessage(e.category + " · " + Fmt.money(e.amountCents) + " " + getString(R.string.egp))
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteExpense(e.id);
                        toast(getString(R.string.deleted));
                        refresh();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private boolean hasSmsPermission() {
        return checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * His turn in a جمعية, as a card for when the notification cannot reach him. The question is
     * only asked from the day he named, and it stops the moment the money is recorded.
     */
    private void renderRoscaCard() {
        View card = findViewById(R.id.rosca_card);
        if (card == null || db == null) {
            return;
        }
        java.util.List<String[]> due = db.roscaDue(System.currentTimeMillis());
        if (due.isEmpty()) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.rosca_text)).setText(
                getString(R.string.rosca_card_text, due.get(0)[1]));
        findViewById(R.id.rosca_open).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RoscaActivity.class));
            }
        });
    }

    /**
     * One ask at a time: the SMS prompt has the first open, so this waits until that is settled.
     * A refusal is not a problem, because every notification has a screen behind it.
     */
    private void askNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (Notify.allowed(this) || Reminders.askedBefore(this)) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences("masrofi", MODE_PRIVATE);
        if (!hasSmsPermission() && !prefs.getBoolean("sms_asked", false)) {
            return;
        }
        Reminders.markAsked(this);
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
    }

    private void showSmsIntro() {
        new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.sms_intro_title)
                .setMessage(R.string.sms_intro_body)
                .setPositiveButton(R.string.sms_allow, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        requestPermissions(new String[]{
                                Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS}, REQ_SMS);
                    }
                })
                .setNegativeButton(R.string.sms_later, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        markSmsAsked();
                        toast(getString(R.string.sms_denied));
                    }
                })
                .show();
    }

    private void markSmsAsked() {
        getSharedPreferences("masrofi", MODE_PRIVATE).edit().putBoolean("sms_asked", true).apply();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_SMS) {
            markSmsAsked();
            if (hasSmsPermission()) {
                runScan();
            } else {
                toast(getString(R.string.sms_denied));
            }
        } else if (requestCode == REQ_WRITE) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                exportCsv();
            }
        }
    }

    private void runScan() {
        if (ScanEngine.lastScan(this) == 0L) {
            // first setup: he picks the period himself, and it starts on a month
            Intent first = new Intent(this, ScanActivity.class);
            first.putExtra(ScanActivity.EXTRA_CHIP, ScanEngine.MONTH);
            startActivity(first);
            return;
        }
        toast(getString(R.string.scan_running));
        int added = scanInbox();
        if (added > 0) {
            toast(Fmt.count(this, R.string.scan_result, added));
        } else {
            toast(getString(R.string.scan_none));
        }
        refresh();
    }

    /** Reads the last 30 days of the SMS inbox and stores anything that looks like spending. */
    private int scanInbox() {
        int added = 0;
        long since = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L;
        SmsParser parser = SmsParser.from(this);
        if (!parser.isLoaded()) {
            return 0;
        }
        Cursor c = null;
        try {
            c = getContentResolver().query(Uri.parse("content://sms/inbox"),
                    new String[]{"address", "body", "date"},
                    "date>?", new String[]{String.valueOf(since)}, "date DESC");
            int guard = 0;
            while (c != null && c.moveToNext() && guard < 1500) {
                guard++;
                String addr = c.getString(0);
                String body = c.getString(1);
                long when = c.getLong(2);
                if (SmsIngest.store(this, db, parser, addr, body, when)) {
                    added++;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return added;
    }

    private void exportCsv() {
        List<Expense> all = db.allExpenses();
        if (all.isEmpty()) {
            toast(getString(R.string.export_empty));
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("التاريخ,الوقت,المبلغ,النوع,الفئة,طريقة الدفع,ملاحظة,المصدر\n");
        SimpleDateFormat d = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat t = new SimpleDateFormat("HH:mm", Locale.US);
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            Date dt = new Date(e.createdAt);
            sb.append(csv(d.format(dt))).append(',')
                    .append(csv(t.format(dt))).append(',')
                    .append(String.format(Locale.US, "%.2f", e.amountCents / 100.0)).append(',')
                    .append(csv("in".equals(e.direction)
                            ? getString(R.string.income_label) : getString(R.string.expense_label))).append(',')
                    .append(csv(e.categoryLabel())).append(',')
                    .append(csv(e.method)).append(',')
                    .append(csv(e.note)).append(',')
                    .append(csv("sms".equals(e.source)
                            ? getString(R.string.sms_source) : getString(R.string.manual_source)))
                    .append('\n');
        }
        String name = "masrofi-"
                + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date()) + ".csv";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) {
                    throw new Exception("media store insert failed");
                }
                OutputStream os = getContentResolver().openOutputStream(uri);
                os.write(sb.toString().getBytes("UTF-8"));
                os.flush();
                os.close();
                lastExportUri = uri;
                showExportDone(name);
            } else {
                if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE);
                    return;
                }
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File f = new File(dir, name);
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(sb.toString().getBytes("UTF-8"));
                fos.flush();
                fos.close();
                lastExportUri = null;
                showExportDone(name);
            }
        } catch (Exception ex) {
            toast(getString(R.string.export_failed) + ": " + ex.getMessage());
        }
    }

    private void showExportDone(final String name) {
        String where = getString(R.string.export_saved_to) + "\nDownloads/" + name;
        AlertDialog.Builder b = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.export_done)
                .setMessage(where)
                .setNegativeButton(R.string.cancel, null);
        if (lastExportUri != null) {
            b.setPositiveButton(R.string.share, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int w) {
                    shareCsv(lastExportUri);
                }
            });
        }
        b.show();
    }

    private void shareCsv(Uri uri) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, getString(R.string.share)));
        } catch (Exception ignored) {
        }
    }

    private static String csv(String v) {
        if (v == null) {
            return "";
        }
        String s = v.replace("\"", "\"\"");
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0) {
            return "\"" + s + "\"";
        }
        return s;
    }
}
