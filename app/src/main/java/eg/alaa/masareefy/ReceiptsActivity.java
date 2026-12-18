package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** صندوق الإيصالات: a box for the paper, kept on the phone. */
public class ReceiptsActivity extends Activity {

    private static final int PICK_IMAGE = 41;
    private ExpenseDb db;
    private LinearLayout list;
    private String attachedUri = "";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "صندوق الإيصالات"));
        Ui.add(root, Ui.muted(this,
                "إيصالاتك محفوظة على الموبايل بس. مفيش رفع لأي مكان."), 8);
        Ui.add(root, Ui.primary(this, "أضف إيصال", new View.OnClickListener() {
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
        List<String[]> rows = db.receipts();
        if (rows.isEmpty()) {
            LinearLayout card = Ui.card(this);
            Ui.add(card, Ui.strong(this, "مفيش إيصالات لسه"), 0);
            Ui.add(card, Ui.muted(this, "أول إيصال تحفظه هيبان هنا، وممكن ترفق صورته."), 8);
            list.addView(card);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy", new Locale("ar", "EG"));
        for (int i = 0; i < rows.size(); i++) {
            final String[] r = rows.get(i);
            LinearLayout card = Ui.card(this);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            String title = r[4] == null || r[4].length() == 0 ? "إيصال" : r[4];
            head.addView(Ui.strong(this, title), new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
            TextView amount = Ui.strong(this, Fmt.money(Long.parseLong(r[3])) + " ج.م");
            MoneyColor.set(amount, R.color.money_expense);
            head.addView(amount);
            card.addView(head);
            Ui.add(card, Ui.muted(this, f.format(new Date(Long.parseLong(r[5])))
                    + (r[2] == null || r[2].length() == 0 ? "" : " · " + r[2])), 6);
            if (r[1] != null && r[1].length() > 0) {
                // The photo he attached has to be openable, or attaching it means nothing.
                final String path = r[1];
                TextView open = Ui.muted(this, getString(R.string.receipt_open));
                open.setTextColor(getResources().getColor(R.color.accent));
                open.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
                open.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Intent view = new Intent(Intent.ACTION_VIEW);
                            view.setDataAndType(Uri.parse(path), "image/*");
                            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(view);
                        } catch (Exception e) {
                            Ui.toast(ReceiptsActivity.this, getString(R.string.receipt_no_viewer));
                        }
                    }
                });
                Ui.add(card, open, 4);
            }
            // Tapping a receipt opens it: the amount, the place and the note are his to correct,
            // and the delete lives inside the same sheet instead of only on a long press.
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editReceipt(r);
                }
            });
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

    /** The receipt he already saved, opened for correction. */
    private void editReceipt(final String[] r) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        form.setPadding(p, p, p, p);
        final EditText merchant = Ui.input(this, "التاجر أو المكان");
        merchant.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        merchant.setText(r[4] == null ? "" : r[4]);
        final EditText amount = Ui.input(this, "المبلغ");
        amount.setText(Fmt.money(Long.parseLong(r[3])));
        final EditText note = Ui.input(this, "ملاحظة (اختياري)");
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        note.setText(r[2] == null ? "" : r[2]);
        form.addView(merchant);
        form.addView(amount);
        form.addView(note);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("تعديل الإيصال")
                .setView(form)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("إلغاء", null)
                .setNeutralButton("حذف", null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String m = merchant.getText().toString().trim();
                        long cents = Fmt.parseCents(amount.getText().toString());
                        if (m.length() == 0 || cents <= 0) {
                            Ui.toast(ReceiptsActivity.this, "اكتب التاجر والمبلغ");
                            return;
                        }
                        db.updateReceipt(Long.parseLong(r[0]), note.getText().toString().trim(),
                                cents, m);
                        dlg.dismiss();
                        render();
                    }
                });
                dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dlg.dismiss();
                        confirmDelete(r[0]);
                    }
                });
            }
        });
        dlg.show();
    }

    private void confirmDelete(final String id) {
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("تحذف الإيصال؟")
                .setPositiveButton("حذف", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        db.deleteReceipt(Long.parseLong(id));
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
        final EditText merchant = Ui.input(this, "التاجر أو المكان");
        merchant.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        final EditText amount = Ui.input(this, "المبلغ");
        final EditText note = Ui.input(this, "ملاحظة (اختياري)");
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        form.addView(merchant);
        form.addView(amount);
        form.addView(note);
        attachedUri = "";
        final TextView attach = Ui.ghost(this, "ارفق صورة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try {
                    startActivityForResult(i, PICK_IMAGE);
                } catch (Throwable t) {
                    Ui.toast(ReceiptsActivity.this, "مفيش تطبيق صور على الجهاز");
                }
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        alp.topMargin = Ui.dp(this, 10);
        form.addView(attach, alp);

        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("إيصال جديد")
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
                        String m = merchant.getText().toString().trim();
                        long cents = Fmt.parseCents(amount.getText().toString());
                        if (m.length() == 0 || cents <= 0) {
                            Ui.toast(ReceiptsActivity.this, "اكتب التاجر والمبلغ");
                            return;
                        }
                        db.insertReceipt(0, attachedUri, note.getText().toString().trim(),
                                cents, m, System.currentTimeMillis());
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            attachedUri = u.toString();
            Ui.toast(this, "اترفقت الصورة");
        }
    }
}
