package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Credit cards: limit, what installments use, what is free, what the next statement asks for. */
public class CardActivity extends Activity {

    private ExpenseDb db;
    private TextView empty;
    private CardAdapter adapter;
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("d MMM", new Locale("ar", "EG"));

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_cards);
        Ui.navBar(this, "library");
        Fonts.load(this);
        db = new ExpenseDb(this);
        empty = (TextView) findViewById(R.id.cards_empty);
        ListView list = (ListView) findViewById(R.id.cards_list);
        adapter = new CardAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                Intent i = new Intent(CardActivity.this, CardDetailActivity.class);
                i.putExtra(CardDetailActivity.EXTRA_CARD_ID, adapter.items.get(pos).id);
                startActivity(i);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                confirmDelete(adapter.items.get(pos));
                return true;
            }
        });
        findViewById(R.id.btn_add_card).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCardDialog();
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.cards_title_label));
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        InstallmentEngine.apply(this);
        reload();
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void reload() {
        adapter.setItems(db.cards());
        empty.setVisibility(adapter.getCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private void showCardDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_card, null);
        final EditText name = (EditText) view.findViewById(R.id.card_name_input);
        final EditText limit = (EditText) view.findViewById(R.id.card_limit_input);
        final EditText start = (EditText) view.findViewById(R.id.card_start_input);
        final EditText closing = (EditText) view.findViewById(R.id.card_closing_input);
        final EditText due = (EditText) view.findViewById(R.id.card_due_input);
        // A card is one of his accounts: say which, so its purchases and installments land there.
        // The choice is a row the app draws itself. A platform Spinner opens a blank white panel
        // over this dialog in this theme, which is the defect he hit on the seasonal month.
        final java.util.List<Account> credits = new java.util.ArrayList<Account>();
        java.util.List<Account> held = db.accountsFull();
        for (int i = 0; i < held.size(); i++) {
            if (held.get(i).isCredit()) {
                credits.add(held.get(i));
            }
        }
        final java.util.List<String> accountLabels = new java.util.ArrayList<String>();
        for (int i = 0; i < credits.size(); i++) {
            Account a = credits.get(i);
            String m = a.mask == null ? "" : a.mask.trim();
            accountLabels.add(m.length() == 0 ? a.name : a.name + " \u2022\u2022" + m);
        }
        final int[] chosenAccount = {0};
        TextView accountRow = Ui.line(this, credits.isEmpty()
                ? getString(R.string.card_no_account)
                : accountLabels.get(0), 14, getResources().getColor(R.color.ink_text));
        accountRow.setBackgroundResource(R.drawable.bg_input);
        accountRow.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        accountRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (credits.isEmpty()) {
                    // Nothing to choose yet: the way out is to add the card account first, not to
                    // save a card that belongs to no account.
                    startActivity(new Intent(CardActivity.this, AddAccountActivity.class));
                    return;
                }
                Ui.choose(CardActivity.this, getString(R.string.card_account_title), null,
                        accountLabels, chosenAccount[0], new Ui.Picker() {
                            @Override
                            public void pick(int which) {
                                chosenAccount[0] = which;
                                accountRow.setText(accountLabels.get(which));
                            }
                        });
            }
        });
        ((android.view.ViewGroup) view).addView(accountRow, 0);
        name.setSelectAllOnFocus(true);
        limit.setSelectAllOnFocus(true);
        start.setSelectAllOnFocus(true);
        closing.setSelectAllOnFocus(true);
        due.setSelectAllOnFocus(true);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.add_card)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nm = name.getText().toString().trim();
                        long limitCents = Fmt.parseCents(limit.getText().toString());
                        int sd = parseDay(start.getText().toString());
                        int cd = parseDay(closing.getText().toString());
                        int dd = parseDay(due.getText().toString());
                        if (nm.length() == 0 || limitCents <= 0 || sd == 0 || cd == 0 || dd == 0) {
                            toast(getString(R.string.bad_input));
                            return;
                        }
                        if (credits.isEmpty()) {
                            // A card with no account behind it is a limit with nothing to spend
                            // from: its purchases and installments would land nowhere.
                            toast(getString(R.string.card_no_account));
                            return;
                        }
                        Card k = new Card();
                        k.name = nm;
                        k.limitCents = limitCents;
                        k.accountId = credits.get(Math.max(0, chosenAccount[0])).id;
                        k.startDay = sd;
                        k.closingDay = cd;
                        k.dueDay = dd;
                        db.insertCard(k);
                        toast(getString(R.string.card_saved));
                        dlg.dismiss();
                        reload();
                    }
                });
            }
        });
        dlg.show();
    }

    private void confirmDelete(final Card k) {
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.delete_card_title)
                .setMessage(k.name)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteCard(k.id);
                        reload();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** A day of the month, up to 31: a month that is shorter clamps it when the dates are worked out. */
    static int parseDay(String raw) {
        try {
            int v = Integer.parseInt(raw.trim());
            if (v < 1 || v > 31) {
                return 0;
            }
            return v;
        } catch (Exception e) {
            return 0;
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private class CardAdapter extends BaseAdapter {

        final List<Card> items = new ArrayList<Card>();

        void setItems(List<Card> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Card getItem(int i) {
            return items.get(i);
        }

        @Override
        public long getItemId(int i) {
            return items.get(i).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(CardActivity.this).inflate(R.layout.row_card, parent, false);
            }
            Card k = items.get(position);
            Calendar today = Calendar.getInstance();
            List<Installment> ins = db.installments(k.id);
            long outstanding = Cards.outstanding(ins, today);
            long available = db.cardAvailable(k.accountId, Cards.available(k, outstanding));
            Calendar closing = Cards.nextClosing(k, today);
            long statement = Cards.statementAmount(ins, closing, today);
            long paidThisCycle = db.cardPaymentsSince(k.id, Cards.lastClosing(k, today).getTimeInMillis());
            // What makes up the next statement: the installments landing on it plus this cycle's purchases.
            String mask = Cards.maskOf(db, k);
            // The cycle opens on the start day, which is not the same as the last closing day.
            long purchases = db.creditPurchasesSince(mask,
                    Cards.cycleOpen(k, closing).getTimeInMillis());
            long cycleTotal = statement + purchases;
            long due = Cards.dueNow(cycleTotal, paidThisCycle);
            Calendar dueDate = Cards.dueFor(k, closing);

            TextView name = (TextView) v.findViewById(R.id.card_name);
            TextView avail = (TextView) v.findViewById(R.id.card_available);
            TextView sub = (TextView) v.findViewById(R.id.card_sub);
            TextView dueLine = (TextView) v.findViewById(R.id.card_due);
            name.setText(k.name);
            avail.setText(getString(R.string.card_available_line,
                    getString(R.string.installment_amount_line, Fmt.money(available))));
            sub.setText(getString(R.string.card_sub_line, Fmt.money(outstanding), Fmt.money(k.limitCents)));
            BankCardStatement bankStatement = db.cardStatement(k, Cards.lastClosing(k, today));
            dueLine.setText(bankStatement == null
                    ? getString(R.string.card_due_line, Fmt.money(due), dayFmt.format(dueDate.getTime()))
                    : getString(R.string.card_statement_amounts, Fmt.money(bankStatement.total),
                            Fmt.money(bankStatement.minimum), bankStatement.shownDate()));

            ((TextView) v.findViewById(R.id.card_split)).setText(getString(R.string.card_split_line,
                    Fmt.money(statement), Fmt.money(purchases), Fmt.money(cycleTotal)));
            TextView gap = (TextView) v.findViewById(R.id.card_gap);
            long bank = db.cardOutstanding(mask);
            if (bank > cycleTotal) {
                gap.setVisibility(View.VISIBLE);
                MoneyColor.warning(gap);
                gap.setText("فيه " + Fmt.money(bank - cycleTotal)
                        + " ج.م مشتريات على الكارت مش مسجلة عندك");
            } else {
                gap.setVisibility(View.GONE);
            }
            Fonts.markBold(name);
            Fonts.markBold(avail);
            Fonts.apply(v);
            return v;
        }
    }
}
