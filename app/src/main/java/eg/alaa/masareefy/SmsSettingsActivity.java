package eg.alaa.masareefy;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** The keyword gate and the background-reading switch, all local. */
public class SmsSettingsActivity extends Activity {

    private LinearLayout box;
    private EditText input;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_sms_settings);
        Fonts.load(this);
        box = (LinearLayout) findViewById(R.id.sms_keyword_box);
        input = (EditText) findViewById(R.id.sms_keyword_input);
        Switch auto = (Switch) findViewById(R.id.sms_auto_switch);
        auto.setChecked(SmsSettings.auto(this));
        auto.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                SmsSettings.setAuto(SmsSettingsActivity.this, on);
            }
        });
        findViewById(R.id.sms_keyword_add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String w = input.getText().toString().trim();
                if (w.length() == 0) {
                    return;
                }
                SmsSettings.add(SmsSettingsActivity.this, w);
                input.setText("");
                buildChips();
                Toast.makeText(SmsSettingsActivity.this, R.string.keyword_saved,
                        Toast.LENGTH_SHORT).show();
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.sms_title));
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean granted = checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED;
        ((TextView) findViewById(R.id.sms_perm_row)).setText(
                granted ? R.string.sms_perm_granted : R.string.sms_perm_missing);
        buildChips();
    }

    private void buildChips() {
        box.removeAllViews();
        List<String> words = SmsSettings.keywords(this);
        LinearLayout row = null;
        for (int i = 0; i < words.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rp.setMargins(0, 0, 0, dp(6));
                row.setLayoutParams(rp);
                box.addView(row);
            }
            row.addView(chip(words.get(i)));
        }
    }

    private TextView chip(final String word) {
        TextView tv = new TextView(this);
        tv.setText("\u2715 " + word);
        tv.setTextSize(11);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setTextColor(0xFFC9D6E2);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(0xFF1B2A45);
        bg.setStroke(dp(1), 0xFF2A3F63);
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SmsSettings.remove(SmsSettingsActivity.this, word);
                buildChips();
            }
        });
        return tv;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
