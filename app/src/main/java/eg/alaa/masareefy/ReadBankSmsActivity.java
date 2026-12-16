package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** اقرأ رسالة بنك: paste a message, see what we understood, then decide whether to record it. */
public class ReadBankSmsActivity extends Activity {

    /** A doubtful message from the queue, so the box arrives filled instead of empty. */
    public static final String EXTRA_BODY = "body";
    /** The queue row this message came from, cleared once he records it. */
    public static final String EXTRA_UNREADABLE_ID = "unreadable_id";

    private SmsParser parser;
    private long unreadableId;
    private EditText paste;
    private LinearLayout result;
    private TextView record;
    private SmsParser.Result parsed;
    private String body = "";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        parser = SmsParser.from(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "اقرأ رسالة بنك"));
        Ui.add(root, Ui.muted(this,
                "الصق نص الرسالة زي ما هي. هنقولك فهمنا إيه، وإنت اللي تقرر تسجلها ولا لأ."), 8);

        paste = Ui.input(this, "الصق نص الرسالة هنا");
        if (getIntent() != null) {
            String prefill = getIntent().getStringExtra(EXTRA_BODY);
            if (prefill != null && prefill.length() > 0) {
                paste.setText(prefill);
            }
            unreadableId = getIntent().getLongExtra(EXTRA_UNREADABLE_ID, 0L);
        }
        paste.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        paste.setSingleLine(false);
        paste.setMinLines(4);
        paste.setGravity(Gravity.TOP | Gravity.START);
        Ui.add(root, paste, 12);

        Ui.add(root, Ui.ghost(this, "اقرأ الرسالة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                read();
            }
        }), 10);

        result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, result, 12);

        record = Ui.primary(this, "سجّلها كمعاملة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        record.setVisibility(View.GONE);
        Ui.add(root, record, 12);

        LinearLayout banks = Ui.card(this);
        Ui.add(banks, Ui.strong(this, "البنوك اللي بنفهمها"), 0);
        List<String> labels = senderLabels();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0) {
                sb.append(" · ");
            }
            sb.append(labels.get(i));
        }
        Ui.add(banks, Ui.muted(this, sb.length() == 0 ? "مفيش أنماط محمّلة" : sb.toString()), 8);
        Ui.add(root, banks, 16);

        Fonts.apply(getWindow().getDecorView());
    }

    private List<String> senderLabels() {
        List<String> out = new ArrayList<String>();
        try {
            InputStream in = getAssets().open("sms_patterns.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            JSONObject root = new JSONObject(bo.toString("UTF-8"));
            JSONArray senders = root.optJSONArray("senders");
            for (int i = 0; senders != null && i < senders.length(); i++) {
                String label = senders.getJSONObject(i).optString("label");
                if (label != null && label.length() > 0) {
                    out.add(label);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void read() {
        body = paste.getText().toString().trim();
        result.removeAllViews();
        record.setVisibility(View.GONE);
        if (body.length() == 0) {
            Ui.add(result, Ui.muted(this, "الصق الرسالة الأول."), 0);
            return;
        }
        parsed = parser.parse("", body);
        LinearLayout card = Ui.card(this);
        if (parsed == null || parsed.amountCents <= 0) {
            Ui.add(card, Ui.strong(this, "مش فاهم الرسالة دي"), 0);
            Ui.add(card, Ui.muted(this,
                    "مفيش مبلغ واضح فيها. ممكن تضيف كلمة من بنكك في إعدادات الرسايل."), 8);
            result.addView(card);
            return;
        }
        TextView amount = Ui.strong(this, Fmt.money(parsed.amountCents) + " ج.م");
        MoneyColor.set(amount, MoneyColor.role("transfer".equals(parsed.kind)
                || "card_payment".equals(parsed.kind), parsed.direction));
        Ui.add(card, amount, 0);
        Ui.add(card, Ui.muted(this, "الاتجاه: "
                + ("in".equals(parsed.direction) ? "داخل" : "خارج")), 8);
        if (parsed.patternLabel.length() > 0) {
            Ui.add(card, Ui.muted(this, "النمط: " + parsed.patternLabel), 4);
        }
        if (parsed.payee.length() > 0) {
            Ui.add(card, Ui.muted(this, "المستفيد: " + parsed.payee), 4);
        } else if (parsed.merchant.length() > 0) {
            Ui.add(card, Ui.muted(this, "التاجر: " + parsed.merchant), 4);
        }
        Ui.add(card, Ui.muted(this, "الفئة: " + (parsed.category.length() == 0
                ? "محتاجة تختارها" : parsed.category)), 4);
        if (parsed.method.length() > 0) {
            Ui.add(card, Ui.muted(this, "طريقة الدفع: " + parsed.method), 4);
        }
        if (parsed.reference.length() > 0) {
            Ui.add(card, Ui.muted(this, "مرجع: " + parsed.reference), 4);
        }
        result.addView(card);
        record.setVisibility(View.VISIBLE);
    }

    private void save() {
        if (parsed == null || parsed.amountCents <= 0) {
            return;
        }
        boolean ok = SmsIngest.store(this, null, parser, "", body, System.currentTimeMillis(), true);
        if (ok && unreadableId > 0) {
            ExpenseDb db = new ExpenseDb(this);
            try {
                db.dismissUnreadable(unreadableId);
            } finally {
                db.close();
            }
            Notify.cancel(this, Notify.ID_UNREADABLE);
        }
        Ui.toast(this, ok ? "اتسجلت، هتلاقيها في الرئيسية للتأكيد" : "مقدرناش نسجلها");
        if (ok) {
            finish();
        }
    }
}
