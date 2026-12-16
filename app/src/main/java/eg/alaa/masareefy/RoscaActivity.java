package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** الجمعية: the circle he pays into every month until his turn comes. */
public class RoscaActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "الجمعية"));
        Ui.add(root, Ui.muted(this,
                "كل واحد بيدفع مبلغ كل شهر، وكل شهر واحد بياخد الدور. بنحسبلك دورك وفلوسك."), 8);
        Ui.add(root, Ui.primary(this, "أضف جمعية", new View.OnClickListener() {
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
        List<String[]> rows = db.roscaList();
        if (rows.isEmpty()) {
            LinearLayout card = Ui.card(this);
            Ui.add(card, Ui.strong(this, "مفيش جمعية مسجلة"), 0);
            Ui.add(card, Ui.muted(this, "لما تضيف جمعية، هنحسبلك المبلغ اللي هتاخده في دورك."), 8);
            list.addView(card);
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            final String[] r = rows.get(i);
            long monthly = Long.parseLong(r[2]);
            int members = Integer.parseInt(r[3]);
            int turn = Integer.parseInt(r[4]);
            int paid = Integer.parseInt(r[7]);
            LinearLayout card = Ui.card(this);
            card.addView(Ui.strong(this, r[1]));
            Ui.add(card, Ui.muted(this, "بتدفع " + Fmt.money(monthly) + " ج.م في الشهر · "
                    + members + " أعضاء · دورك رقم " + turn), 6);
            final long payoutCents = r.length > 8 ? Long.parseLong(r[8]) : 0L;
            final long payoutAt = r.length > 9 ? Long.parseLong(r[9]) : 0L;
            final long receivedAt = r.length > 10 ? Long.parseLong(r[10]) : 0L;
            final java.text.SimpleDateFormat df =
                    new java.text.SimpleDateFormat("d MMM yyyy", new java.util.Locale("ar", "EG"));
            if (payoutCents > 0 && payoutAt > 0) {
                Ui.add(card, Ui.muted(this, "دورك يوم " + df.format(new java.util.Date(payoutAt))
                        + " وهتاخد " + Fmt.money(payoutCents) + " ج.م"), 4);
            } else {
                Ui.add(card, Ui.muted(this, "لما يجي دورك هتاخد "
                        + Fmt.money(monthly * members) + " ج.م"), 4);
            }
            if (receivedAt > 0) {
                Ui.add(card, Ui.muted(this, "قبضت " + Fmt.money(payoutCents) + " ج.م يوم "
                        + df.format(new java.util.Date(receivedAt))), 4);
            } else if (payoutCents > 0 && payoutAt > 0 && payoutAt <= System.currentTimeMillis()) {
                Ui.add(card, Ui.primary(this, "قبضت الدور؟", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        receiveDialog(r[0], payoutCents);
                    }
                }), 10);
            }
            Ui.add(card, Ui.muted(this, "دفعت " + paid + " مرة"), 4);
            if (r[6] != null && r[6].length() > 0) {
                Ui.add(card, Ui.muted(this, r[6]), 4);
            }
            final long roscaId = Long.parseLong(r[0]);
            List<String[]> payments = db.roscaPayments(roscaId);
            java.text.SimpleDateFormat pf =
                    new java.text.SimpleDateFormat("d MMM yyyy", new java.util.Locale("ar", "EG"));
            for (int p = 0; p < payments.size(); p++) {
                final String[] pay = payments.get(p);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.addView(Ui.muted(this, "دفعة " + Fmt.money(Long.parseLong(pay[1])) + " ج.م · "
                        + pf.format(new java.util.Date(Long.parseLong(pay[2])))),
                        new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
                if (p == 0) {
                    // Only the last one can be undone: an older row would leave a hole he cannot
                    // reason about, and the wrong-month tap is always the newest.
                    TextView undo = Ui.ghost(this, "امسح", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            db.deleteRoscaPayment(Long.parseLong(pay[0]));
                            render();
                        }
                    });
                    row.addView(undo);
                }
                Ui.add(card, row, 6);
            }
            Ui.add(card, Ui.ghost(this, "سجّل دفعة الشهر", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmPay(r);
                }
            }), 10);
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

    private void confirmPay(final String[] r) {
        final long id = Long.parseLong(r[0]);
        final long monthly = Long.parseLong(r[2]);
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("تسجيل دفعة الجمعية")
                .setMessage(Fmt.money(monthly) + " ج.م لـ " + r[1]
                        + ". هتتسجل مصروف في «أقساط».")
                .setPositiveButton("سجّل", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        pickMethod(new Method() {
                            @Override
                            public void chosen(String method, long accountId) {
                                db.addRoscaPayment(id, monthly, System.currentTimeMillis(),
                                        method, accountId);
                                render();
                            }
                        });
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        dlg.show();
        Dialogs.style(dlg, false);
    }

    /** Where the money moved: cash in hand, or one of the accounts he holds. */
    private interface Method {
        void chosen(String method, long accountId);
    }

    private void pickMethod(final Method then) {
        final List<Account> accounts = new ArrayList<Account>();
        for (Account a : db.accountsFull()) {
            if (!a.isCredit() && !a.isAsset()) {
                accounts.add(a);
            }
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout cash = Ui.rowItem(this, "كاش", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                holder[0].dismiss();
                then.chosen("كاش", 0L);
            }
        });
        box.addView(cash);
        for (int i = 0; i < accounts.size(); i++) {
            final Account a = accounts.get(i);
            LinearLayout row = Ui.rowItem(this, a.name, Fmt.money(a.balanceCents) + " ج.م",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            holder[0].dismiss();
                            then.chosen(a.name, a.id);
                        }
                    });
            Ui.add(box, row, 6);
        }
        holder[0] = new Dialogs.ThemedBuilder(this)
                .setTitle("فلوس منين؟")
                .setView(box)
                .setNegativeButton("إلغاء", null)
                .create();
        holder[0].show();
        Dialogs.style(holder[0], false);
    }

    /** His turn: the pot arrived, as cash or into an account, and it is income in «جمعية». */
    private void receiveDialog(final String id, final long payoutCents) {
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("قبضت الدور؟")
                .setMessage(Fmt.money(payoutCents) + " ج.م هتتسجل دخل في «جمعية».")
                .setPositiveButton("قبضت", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        pickMethod(new Method() {
                            @Override
                            public void chosen(String method, long accountId) {
                                db.markRoscaReceived(Long.parseLong(id),
                                        System.currentTimeMillis(), method, accountId);
                                render();
                            }
                        });
                    }
                })
                .setNegativeButton("لسه", null)
                .create();
        dlg.show();
        Dialogs.style(dlg, false);
    }

    private void confirmDelete(final String id) {
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("تحذف الجمعية؟")
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        db.deleteRosca(Long.parseLong(id));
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
        final EditText name = Ui.input(this, "اسم الجمعية");
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        final EditText monthly = Ui.input(this, "المبلغ الشهري");
        final EditText members = Ui.input(this, "عدد الأعضاء");
        final EditText turn = Ui.input(this, "دورك رقم");
        final EditText payout = Ui.input(this, "هتقبض كام في دورك (اختياري)");
        final LinearLayout when = Ui.rowItem(this, "دورك يوم", "اختار التاريخ", null);
        final long[] payoutAt = new long[]{0L};
        when.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Calendar now = Calendar.getInstance();
                new android.app.DatePickerDialog(RoscaActivity.this,
                        new android.app.DatePickerDialog.OnDateSetListener() {
                            @Override
                            public void onDateSet(android.widget.DatePicker view, int year,
                                                  int month, int day) {
                                Calendar c = Calendar.getInstance();
                                c.set(year, month, day, 0, 0, 0);
                                c.set(Calendar.MILLISECOND, 0);
                                payoutAt[0] = c.getTimeInMillis();
                                ((TextView) when.getChildAt(1)).setText(new java.text.SimpleDateFormat(
                                        "d MMM yyyy", new java.util.Locale("ar", "EG")).format(c.getTime()));
                            }
                        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH),
                        now.get(Calendar.DAY_OF_MONTH)).show();
            }
        });
        form.addView(name);
        form.addView(monthly);
        form.addView(members);
        form.addView(turn);
        form.addView(payout);
        Ui.add(form, when, 8);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("جمعية جديدة")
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
                        String n = name.getText().toString().trim();
                        long m = Fmt.parseCents(monthly.getText().toString());
                        int mem = num(members.getText().toString());
                        int t = num(turn.getText().toString());
                        if (n.length() == 0 || m <= 0 || mem <= 0) {
                            Ui.toast(RoscaActivity.this, "اكتب الاسم والمبلغ وعدد الأعضاء");
                            return;
                        }
                        long newId = db.insertRosca(n, m, mem,
                                Math.max(1, Math.min(t == 0 ? 1 : t, mem)),
                                Calendar.getInstance().getTimeInMillis(), "");
                        long payoutCents = Fmt.parseCents(payout.getText().toString());
                        if (payoutCents > 0 || payoutAt[0] > 0) {
                            db.setRoscaPayout(newId, Math.max(0L, payoutCents), payoutAt[0]);
                        }
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    private static int num(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
