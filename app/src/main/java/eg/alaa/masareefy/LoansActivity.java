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
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** دفتر السلف: who owes him and who he owes, in one honest list. */
public class LoansActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout list;
    private LinearLayout figures;
    private String direction = "out";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "دفتر السلف"));
        Ui.add(root, Ui.muted(this, "السلف اللي بينك وبين الناس. مفيش حد بيتسجل تلقائي."), 8);
        figures = new LinearLayout(this);
        figures.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, figures, 12);
        Ui.add(root, Ui.primary(this, "أضف سلفة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addDialog();
            }
        }), 12);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, list, 8);
        render();
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void render() {
        list.removeAllViews();
        figures.removeAllViews();
        List<String[]> rows = db.loans();
        long owedToMe = 0, iOwe = 0;
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            if (Long.parseLong(r[7]) != 0) {
                continue;
            }
            long amount = Long.parseLong(r[3]);
            long paid = paidOf(r);
            long remaining = Math.max(0L, amount - paid);
            if ("out".equals(r[2])) {
                owedToMe += remaining;
            } else {
                iOwe += remaining;
            }
        }
        figures.addView(Ui.figures(this,
                new String[]{Fmt.money(owedToMe), Fmt.money(iOwe)},
                new String[]{"ليا عند الناس", "عليا للناس"}));

        if (rows.isEmpty()) {
            LinearLayout card = Ui.card(this);
            Ui.add(card, Ui.strong(this, "الدفتر فاضي"), 0);
            Ui.add(card, Ui.muted(this, "سلفة لحد أو سلفة من حد، سجّلها هنا عشان تفضل فاكرها."), 8);
            list.addView(card);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy", new Locale("ar", "EG"));
        for (int i = 0; i < rows.size(); i++) {
            final String[] r = rows.get(i);
            boolean settled = Long.parseLong(r[7]) != 0;
            final long amount = Long.parseLong(r[3]);
            final long paid = paidOf(r);
            final long remaining = Math.max(0L, amount - paid);
            LinearLayout card = Ui.card(this);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            head.addView(Ui.strong(this, r[1]), new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
            // A part-paid loan shows what is left, with the original under it, never the full
            // amount as if nothing had come back.
            head.addView(Ui.strong(this, Fmt.money(settled || paid == 0 ? amount : remaining) + " ج.م"));
            card.addView(head);
            String dir = "out".equals(r[2]) ? "سلفت " + r[1] : "خدت سلفة من " + r[1];
            Ui.add(card, Ui.muted(this, dir + " · " + f.format(new Date(Long.parseLong(r[5])))
                    + (settled ? " · اتقضت" : "")), 6);
            if (paid > 0 && !settled) {
                Ui.add(card, Ui.muted(this, "اتسدد " + Fmt.money(paid) + " من "
                        + Fmt.money(amount) + " ج.م · فاضل " + Fmt.money(remaining) + " ج.م"), 6);
            }
            if (r[4] != null && r[4].length() > 0) {
                Ui.add(card, Ui.muted(this, r[4]), 4);
            }
            if (!settled) {
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                TextView part = Ui.ghost(this, "سدّد جزء", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        payDialog(r[0], remaining);
                    }
                });
                LinearLayout.LayoutParams one = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
                one.setMarginEnd(Ui.dp(this, 8));
                actions.addView(part, one);
                TextView all = Ui.ghost(this, "سدّد الكل", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        db.settleLoan(Long.parseLong(r[0]), System.currentTimeMillis());
                        render();
                    }
                });
                actions.addView(all, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
                Ui.add(card, actions, 10);
            }
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmDelete(r[0]);
                    return true;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
            lp.topMargin = Ui.dp(this, 10);
            list.addView(card, lp);
        }
    }

    /** The amount already paid on one row; older rows that predate the column count as nothing. */
    private static long paidOf(String[] row) {
        return row.length > 8 ? Long.parseLong(row[8]) : 0L;
    }

    /**
     * Part of a loan coming back. The box opens with what is still owed, so the common case is one
     * tap, and he can type a smaller figure for a part payment.
     */
    private void payDialog(final String id, long remaining) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16);
        form.setPadding(pad, pad, pad, pad);
        final EditText amount = Ui.input(this, "المبلغ اللي رجع");
        amount.setText(Fmt.moneyPlain(remaining));
        form.addView(amount);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("سدّد جزء")
                .setView(form)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("إلغاء", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        long cents = Fmt.parseCents(amount.getText().toString());
                        if (cents <= 0) {
                            Ui.toast(LoansActivity.this, "اكتب المبلغ اللي رجع");
                            return;
                        }
                        db.payLoan(Long.parseLong(id), cents, System.currentTimeMillis());
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    private void confirmDelete(final String id) {
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("تحذف السلفة؟")
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        db.deleteLoan(Long.parseLong(id));
                        render();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        dlg.show();
        Dialogs.style(dlg, true);
    }

    private void addDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        form.setPadding(p, p, p, p);
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        final TextView outChip = Ui.chip(this, "سلفت حد", true, getColor(R.color.accent));
        final TextView inChip = Ui.chip(this, "خدت سلفة", false, 0xFFF4C21B);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        plp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        pills.addView(outChip, plp);
        LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        plp2.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        pills.addView(inChip, plp2);
        // The chips need their own strip: without this they sit over the name field below them.
        LinearLayout.LayoutParams pillsLp =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        pillsLp.bottomMargin = Ui.dp(this, 12);
        final EditText person = Ui.input(this, "اسم الشخص");
        person.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        final EditText amount = Ui.input(this, "المبلغ");
        final EditText note = Ui.input(this, "ملاحظة (اختياري)");
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        form.addView(pills, pillsLp);
        form.addView(person);
        form.addView(amount);
        form.addView(note);
        outChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction = "out";
                paint(outChip, true);
                paint(inChip, false);
            }
        });
        inChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction = "in";
                paint(outChip, false);
                paint(inChip, true);
            }
        });
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("سلفة جديدة")
                .setView(form)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("إلغاء", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nm = person.getText().toString().trim();
                        long cents = Fmt.parseCents(amount.getText().toString());
                        if (nm.length() == 0 || cents <= 0) {
                            Ui.toast(LoansActivity.this, "اكتب الاسم والمبلغ");
                            return;
                        }
                        db.insertLoan(nm, direction, cents, note.getText().toString().trim(),
                                System.currentTimeMillis(), 0);
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    private void paint(TextView chip, boolean on) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(Ui.dp(this, 18));
        d.setColor(on ? getColor(R.color.accent) : 0xFFFFF6EC);
        d.setStroke(Ui.dp(this, 1), on ? getColor(R.color.accent) : 0xFFEADFD2);
        chip.setBackground(d);
        chip.setTextColor(on ? 0xFF06101A : 0xFF8A7A6B);
    }
}
