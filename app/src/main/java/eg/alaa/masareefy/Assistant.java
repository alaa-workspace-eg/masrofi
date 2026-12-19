package eg.alaa.masareefy;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;
import android.widget.Toast;

/**
 * The middle bar slot: hand this month's summary to Instinct.
 *
 * <p>This app has no internet permission and never will, so it cannot send anything itself. It
 * does the two things that need no network and no knowledge of the other app's package: it puts
 * the summary on the clipboard with a toast that says so, then opens the assistant. It finds the
 * assistant by its launcher label rather than a hard-coded package, because a wrong package name
 * would either open nothing or open the wrong app; when nothing matches it opens the share sheet,
 * where he picks Instinct himself and the text arrives in the chat either way.
 */
final class Assistant {

    private static final String TAG = "masroofi-assistant";
    /** Launcher labels the assistant is known by, checked case-insensitively. */
    private static final String[] LABELS = {"instinct"};
    /** Packages to try first when they are installed, before falling back to the label scan. */
    private static final String[] PACKAGES = {"ai.instinct.app", "com.instinct.app",
            "app.instinct.android"};

    private Assistant() {
    }

    static void handoff(Activity a) {
        String text;
        ExpenseDb db = new ExpenseDb(a);
        try {
            text = AuraSummary.monthText(a, db);
        } finally {
            db.close();
        }
        copy(a, text);
        final String summary = text;
        final String found = find(a);
        // The button used to copy and then leave the screen exactly as it was, which on a phone
        // with no assistant installed looked like a dead button: a toast is gone before anyone can
        // read it. The summary now shows in a sheet first, so the press always does something
        // visible, and sending is one more tap from there.
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(a);
        b.setTitle(R.string.aura_sheet_title);
        b.setMessage(summary);
        b.setNegativeButton(R.string.got_it, null);
        b.setPositiveButton(R.string.assistant_send, new android.content.DialogInterface.OnClickListener() {
            @Override
            public void onClick(android.content.DialogInterface d, int which) {
                deliver(a, summary, found);
            }
        });
        b.show();
        Log.i(TAG, "copy chars=" + text.length() + " found=" + (found == null ? "none" : found));
    }

    /** Hands the text to the assistant when it can be named, otherwise to the share sheet. */
    private static void deliver(Activity a, String text, String found) {
        if (found != null) {
            Intent open = a.getPackageManager().getLaunchIntentForPackage(found);
            if (open != null) {
                try {
                    a.startActivity(open);
                    return;
                } catch (Exception e) {
                    Log.w(TAG, "launch failed", e);
                }
            }
        }
        // No assistant on this phone that we can name: the share sheet still gets the text to it.
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        try {
            a.startActivity(Intent.createChooser(send, a.getString(R.string.assistant_share)));
        } catch (Exception e) {
            Log.w(TAG, "share failed", e);
        }
    }

    private static void copy(Activity a, String text) {
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(a.getString(R.string.aura_sheet_title), text));
        }
    }

    /** The installed assistant, or null when this phone does not have one we can name. */
    private static String find(Activity a) {
        PackageManager pm = a.getPackageManager();
        for (String pkg : PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0);
                return pkg;
            } catch (Exception ignored) {
            }
        }
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            if (info.activityInfo == null || info.activityInfo.packageName == null) {
                continue;
            }
            if (a.getPackageName().equals(info.activityInfo.packageName)) {
                continue;
            }
            CharSequence label = info.loadLabel(pm);
            String name = label == null ? "" : label.toString().toLowerCase(java.util.Locale.ROOT);
            for (String want : LABELS) {
                if (name.contains(want)) {
                    return info.activityInfo.packageName;
                }
            }
        }
        return null;
    }
}
