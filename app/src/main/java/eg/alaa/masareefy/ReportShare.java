package eg.alaa.masareefy;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;

import java.io.File;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit one-tap export; Android asks where to share, and this code never picks an app or recipient. */
final class ReportShare {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private ReportShare() {}

    static void month(Activity host, TextView button, Calendar month) {
        Calendar selected = (Calendar) month.clone();
        share(host, button, db -> MonthReport.build(host.getApplicationContext(), db, selected));
    }

    static void scheduled(Activity host, TextView button, ReportSchedule.Due due) {
        share(host, button, db -> MonthReport.scheduled(host.getApplicationContext(), db, due));
    }

    private interface Build { File pdf(ExpenseDb db) throws java.io.IOException; }

    private static void share(Activity host, TextView button, Build build) {
        CharSequence label = button.getText();
        button.setEnabled(false);
        button.setText("بيجهّز التقرير…");
        WORKER.execute(() -> {
            File report = null;
            try (ExpenseDb db = new ExpenseDb(host.getApplicationContext())) {
                report = build.pdf(db);
            } catch (Exception ignored) {
                // No path, expenses, or PDF contents in logs.
            }
            File finished = report;
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                button.setText(label);
                button.setEnabled(true);
                if (finished == null) {
                    Ui.toast(host, "التقرير متجهزش. جرّب تاني.");
                    return;
                }
                try {
                    Uri uri = ReportFiles.uriFor(finished);
                    Intent send = new Intent(Intent.ACTION_SEND).setType("application/pdf")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    send.setClipData(ClipData.newRawUri("تقرير مصروفي", uri));
                    host.startActivity(Intent.createChooser(send, "شارك تقرير مصروفي"));
                } catch (android.content.ActivityNotFoundException e) {
                    Ui.toast(host, "مفيش تطبيق متاح لمشاركة التقرير.");
                }
            });
        });
    }
}
