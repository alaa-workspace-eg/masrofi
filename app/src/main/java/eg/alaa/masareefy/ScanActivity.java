package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The scan he starts himself: pick a period, see the count first, then read it. */
public class ScanActivity extends Activity {

    public static final String EXTRA_CHIP = "chip";

    private int chip = ScanEngine.SINCE_LAST;
    private final TextView[] chips = new TextView[ScanEngine.LABELS.length];
    private TextView windowCaption;
    private TextView countLine;
    private TextView resultLine;
    private TextView badLink;
    private TextView start;
    private EditText fromDate;
    private long fromMillis;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        chip = getIntent().getIntExtra(EXTRA_CHIP, ScanEngine.SINCE_LAST);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "افحص رسايل البنك"));
        Ui.add(root, Ui.muted(this,
                "بنقرأ رسايل البنك اللي على الموبايل في المدة اللي تختارها. مفيش رسالة بتطلع من الجهاز."), 8);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, rows, 14);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 3; k++) {
                final int idx = r * 3 + k;
                TextView ch = Ui.chip(this, ScanEngine.LABELS[idx], false, getColor(R.color.accent));
                ch.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pick(idx);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
                int m = Ui.dp(this, 3);
                lp.setMargins(m, m, m, m);
                row.addView(ch, lp);
                chips[idx] = ch;
            }
            rows.addView(row);
        }

        // Every chip press refreshes this line, including a press on the chip that is already
        // chosen: without it that press looked like a dead control.
        windowCaption = Ui.muted(this, "");
        windowCaption.setTextDirection(android.view.View.TEXT_DIRECTION_RTL);
        Ui.add(root, windowCaption, 8);

        fromDate = Ui.input(this, "يوم/شهر/سنة");
        fromDate.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        fromDate.setVisibility(View.GONE);
        // The field starts with a real date and every keystroke re-counts, so the line under it
        // never sits on "اكتب التاريخ الأول" while a date is already in the box.
        fromDate.setText(defaultFrom());
        fromMillis = parseDate(fromDate.getText().toString());
        fromDate.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                fromMillis = parseDate(s.toString());
                if (chip == ScanEngine.FROM) {
                    refreshCount();
                }
            }
        });
        Ui.add(root, fromDate, 10);

        countLine = Ui.line(this, "", 15, getResources().getColor(R.color.ink_text));
        Fonts.markBold(countLine);
        Ui.add(root, countLine, 16);

        start = Ui.primary(this, "ابدأ الفحص", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startScan();
            }
        });
        Ui.add(root, start, 12);

        resultLine = Ui.line(this, "", 13, getResources().getColor(R.color.ink_text));
        resultLine.setBackgroundResource(R.drawable.bg_input);
        resultLine.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        resultLine.setVisibility(View.GONE);
        Ui.add(root, resultLine, 16);

        badLink = Ui.muted(this, "شوف الرسايل اللي مفهمناهاش");
        badLink.setVisibility(View.GONE);
        badLink.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        badLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBad();
            }
        });
        Ui.add(root, badLink, 4);

        pick(chip);
        Fonts.apply(getWindow().getDecorView());
    }

    private void pick(int idx) {
        chip = idx;
        for (int i = 0; i < chips.length; i++) {
            TextView fresh = Ui.chip(this, ScanEngine.LABELS[i], i == chip, getColor(R.color.accent));
            final int fi = i;
            fresh.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pick(fi);
                }
            });
            LinearLayout parent = (LinearLayout) chips[i].getParent();
            int at = parent.indexOfChild(chips[i]);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) chips[i].getLayoutParams();
            parent.removeViewAt(at);
            parent.addView(fresh, at, lp);
            chips[i] = fresh;
        }
        fromDate.setVisibility(chip == ScanEngine.FROM ? View.VISIBLE : View.GONE);
        if (windowCaption != null) {
            windowCaption.setText(getString(R.string.scan_window_now, ScanEngine.LABELS[idx]));
        }
        resultLine.setVisibility(View.GONE);
        badLink.setVisibility(View.GONE);
        refreshCount();
    }

    private long since() {
        if (chip == ScanEngine.FROM) {
            fromMillis = parseDate(fromDate.getText().toString());
        }
        return ScanEngine.sinceFor(this, chip, fromMillis);
    }

    private String defaultFrom() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MONTH, -1);
        return new SimpleDateFormat("d/M/yyyy", Locale.US).format(c.getTime());
    }

    private long parseDate(String raw) {
        // A date he typed is either a date or not one. Falling back to "a month ago" silently
        // would scan a period he did not ask for and show a count for it.
        String clean = Fmt.latin(raw == null ? "" : raw.trim());
        if (clean.length() == 0) {
            return 0;
        }
        try {
            SimpleDateFormat f = new SimpleDateFormat("d/M/yyyy", Locale.US);
            f.setLenient(false);
            java.text.ParsePosition pos = new java.text.ParsePosition(0);
            Date d = f.parse(clean, pos);
            if (d == null || pos.getIndex() != clean.length()) {
                return 0;
            }
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    private void refreshCount() {
        if (chip == ScanEngine.FROM && fromMillis <= 0) {
            countLine.setText("التاريخ مش مفهوم — اكتبه زي 15/10/2026");
            return;
        }
        countLine.setText("بنجهز العدد…");
        final long since = since();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int n = ScanEngine.messages(ScanActivity.this, since).size();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        countLine.setText(n == 0 ? "مفيش رسايل بنك في المدة دي"
                                : n + " رسالة بنك في المدة دي");
                    }
                });
            }
        }).start();
    }

    private void startScan() {
        final long since = since();
        // ScanEngine falls back to today when the date is missing, which would scan a period he
        // did not ask for. Refuse here instead, where he can see why.
        if (chip == ScanEngine.FROM && fromMillis <= 0) {
            countLine.setText("التاريخ مش مفهوم — اكتبه زي 15/10/2026");
            return;
        }
        start.setEnabled(false);
        start.setText("بيفحص…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int[] r = ScanEngine.run(ScanActivity.this, since);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        start.setEnabled(true);
                        start.setText("ابدأ الفحص");
                        resultLine.setVisibility(View.VISIBLE);
                        String msg = "قريت " + r[0] + " رسالة، اتسجلت " + r[1];
                        if (r.length > 3 && r[3] > 0) {
                            msg = msg + "، و" + r[3] + " كانت متسجلة قبل كده";
                        }
                        if (r[2] > 0) {
                            msg = msg + "، و" + r[2] + " محتاجة قرار";
                        } else {
                            msg = msg + ". مفيش رسالة وقفت";
                        }
                        resultLine.setText(msg);
                        badLink.setVisibility(r[2] > 0 ? View.VISIBLE : View.GONE);
                    }
                });
            }
        }).start();
    }

    private void showBad() {
        List<String> bad = ScanEngine.LAST_BAD;
        List<String> lines = new ArrayList<String>();
        for (int i = 0; i < bad.size() && i < 8; i++) {
            lines.add(bad.get(i));
        }
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("رسايل محتاجة قرار")
                .setView(Ui.listBody(this, null, lines, null))
                .setPositiveButton("تمام", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                    }
                })
                .create();
        dlg.show();
        Dialogs.style(dlg, true);
    }
}
