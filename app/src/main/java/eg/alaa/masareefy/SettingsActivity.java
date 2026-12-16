package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** الإعدادات: the small set he actually changes. */
public class SettingsActivity extends Activity {

    private ExpenseDb db;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "الإعدادات"));

        LinearLayout first = Ui.card(this);
        Ui.add(first, Ui.strong(this, "الرسايل"), 0);
        first.addView(Ui.rowItem(this, "قراءة رسايل البنك", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, SmsSettingsActivity.class));
            }
        }));
        int waiting = db.unreadableCount();
        first.addView(Ui.rowItem(this, getString(R.string.unreadable_row),
                waiting > 0 ? Fmt.digits(String.valueOf(waiting)) : "",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, UnreadableActivity.class));
                    }
                }));
        first.addView(Ui.rowItem(this, "افحص رسايل البنك دلوقتي", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, ScanActivity.class));
            }
        }));
        Ui.add(root, first, 12);

        LinearLayout second = Ui.card(this);
        Ui.add(second, Ui.strong(this, "فلوسك"), 0);
        second.addView(Ui.rowItem(this, "دورة الشهر", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, CycleActivity.class));
            }
        }));
        second.addView(Ui.rowItem(this, "النسخ الاحتياطي", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, BackupActivity.class));
            }
        }));
        second.addView(Ui.rowItem(this, "مواعيد التقرير", "", v ->
                startActivity(new Intent(this, ReportScheduleActivity.class))));
        second.addView(Ui.rowItem(this, getString(R.string.settings_reminders), "",
                v -> startActivity(new Intent(this, ReminderActivity.class))));
        Ui.add(root, second, 12);

        // المكتبة left the bar when the fourth tab became الإعدادات, so its index lives here now.
        LinearLayout libraryCard = Ui.card(this);
        libraryCard.addView(Ui.rowItem(this, "المكتبة", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, LibraryActivity.class));
            }
        }));
        Ui.add(root, libraryCard, 12);

        LinearLayout data = Ui.card(this);
        Ui.add(data, Ui.strong(this, "البيانات"), 0);
        data.addView(Ui.rowItem(this, "تصدير المصاريف", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, LibraryActivity.class)
                        .putExtra(MainActivity.EXTRA_ACTION, "export"));
            }
        }));
        data.addView(Ui.rowItem(this, "قواعد التجار", "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, LibraryActivity.class)
                        .putExtra(MainActivity.EXTRA_ACTION, "rules"));
            }
        }));
        Ui.add(root, data, 12);

        LinearLayout third = Ui.card(this);
        Ui.add(third, Ui.strong(this, "الشكل"), 0);
        final LinearLayout hide = Ui.rowItem(this, "إخفاء الأرقام",
                Fmt.hideAmounts ? "مقفول" : "مفتوح", null);
        hide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Fmt.hideAmounts = !Fmt.hideAmounts;
                ((TextView) hide.getChildAt(1)).setText(Fmt.hideAmounts ? "مقفول" : "مفتوح");
            }
        });
        third.addView(hide);
        Ui.add(root, third, 12);

        LinearLayout about = Ui.card(this);
        Ui.add(about, Ui.strong(this, "عن التطبيق"), 0);
        Ui.add(about, Ui.muted(this,
                "مصاريفي · نسخة " + version() + "\nكل حاجة على الموبايل. مفيش إنترنت، ومفيش حساب، "
                        + "ومفيش تحليلات. محدش بيشوف أرقامك غيرك."), 8);
        Ui.add(root, about, 12);

        Fonts.apply(getWindow().getDecorView());
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "1.0";
        }
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }
}
