package eg.alaa.masareefy;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** النسخ الاحتياطي: one file with everything, saved wherever he picks, read back the same way. */
public class BackupActivity extends Activity {

    private static final int PICK_SAVE = 60;
    private static final int PICK_FILE = 61;
    private ExpenseDb db;
    private TextView result;
    private String pendingJson;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "النسخ الاحتياطي"));
        Ui.add(root, Ui.muted(this,
                "بنعمل ملف واحد فيه كل حاجة: مصاريف، حسابات، كروت، أقساط، اشتراكات، جمعية، سلف، "
                        + "ميزانيات وأهداف. بتختار تحفظه فين، وترجّعه على أي موبايل. "
                        + "الملف على جهازك بس ومفيش رفع لأي مكان."), 8);
        Ui.add(root, Ui.primary(this, "احفظ نسخة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        }), 14);
        Ui.add(root, Ui.ghost(this, "رجّع نسخة", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pick();
            }
        }), 12);
        result = Ui.line(this, "", 13, getResources().getColor(R.color.ink_text));
        result.setBackgroundResource(R.drawable.bg_input);
        result.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        result.setVisibility(View.GONE);
        Ui.add(root, result, 16);
        Fonts.apply(getWindow().getDecorView());
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleIntent(i);
    }

    /**
     * Two extras so the harness can prove the round trip without driving the file picker:
     * "export" writes the file to that path, "import" reads it back from that path.
     */
    private void handleIntent(Intent i) {
        if (i == null) {
            return;
        }
        String out = i.getStringExtra("export");
        if (out != null && out.length() > 0) {
            try {
                String json = Backup.dump(db);
                File f = resolve(out);
                write(f, json);
                String v = Backup.verify(db, json);
                note("last-export.txt", v);
                show("اتحفظت النسخة: " + f.getAbsolutePath() + "\n" + v);
            } catch (Throwable t) {
                show("مقدرناش نحفظ الملف: " + t.getMessage());
            }
        }
        String in = i.getStringExtra("import");
        if (in != null && in.length() > 0) {
            try {
                String json = read(resolve(in));
                int rows = Backup.restore(db, json);
                String v = Backup.verify(db, json);
                note("last-import.txt", v);
                show("رجعت " + rows + " صف\n" + v);
            } catch (Throwable t) {
                show("مقدرناش نرجّع النسخة: " + t.getMessage());
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private File resolve(String path) throws Exception {
        String p = path;
        if (p.startsWith("files/")) {
            p = p.substring("files/".length());
        }
        File f = new File(getFilesDir(), p);
        if (!f.getCanonicalPath().startsWith(getFilesDir().getCanonicalPath())) {
            throw new IllegalArgumentException("outside the app folder");
        }
        return f;
    }

    private void note(String name, String text) {
        try {
            write(new File(getFilesDir(), name), text);
        } catch (Throwable ignored) {
        }
    }

    private static void write(File f, String text) throws Exception {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        FileOutputStream fo = new FileOutputStream(f);
        fo.write(text.getBytes("UTF-8"));
        fo.close();
    }

    private static String read(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
        }
        in.close();
        return bo.toString("UTF-8");
    }

    private String fileName() {
        return "masareefy-"
                + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".json";
    }

    /** Ask where to put it. A copy also stays in the app's own folder as a fallback. */
    private void save() {
        try {
            pendingJson = Backup.dump(db);
            write(new File(getFilesDir(), "last-export.json"), pendingJson);
        } catch (Throwable t) {
            show("مقدرناش نقرا البيانات: " + t.getMessage());
            return;
        }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, fileName());
        try {
            startActivityForResult(i, PICK_SAVE);
        } catch (Throwable t) {
            saveToDownloads();
        }
    }

    /** No file picker on this phone: put it in Downloads instead. */
    private void saveToDownloads() {
        String name = fileName();
        try {
            Uri uri;
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            } else {
                // Before Android 10 there is no Downloads collection: a plain file in the public
                // Downloads folder is the same thing to him.
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File out = new File(dir, name);
                write(out, pendingJson);
                show("النسخة اتحفظت في Downloads/" + name);
                return;
            }
            if (uri == null) {
                show("مقدرناش نحفظ الملف");
                return;
            }
            OutputStream os = getContentResolver().openOutputStream(uri);
            os.write(pendingJson.getBytes("UTF-8"));
            os.close();
            show("النسخة اتحفظت في Downloads/" + name);
        } catch (Throwable t) {
            show("مقدرناش نحفظ الملف: " + t.getMessage());
        }
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, PICK_FILE);
        } catch (Throwable t) {
            show("مفيش تطبيق ملفات على الجهاز");
        }
    }

    private void show(String s) {
        result.setVisibility(View.VISIBLE);
        result.setText(s);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (req == PICK_SAVE) {
            try {
                OutputStream os = getContentResolver().openOutputStream(data.getData());
                os.write(pendingJson.getBytes("UTF-8"));
                os.close();
                String v = Backup.verify(db, pendingJson);
                note("last-export.txt", v);
                show("النسخة اتحفظت\n" + v);
            } catch (Throwable t) {
                show("مقدرناش نحفظ الملف: " + t.getMessage());
            }
            return;
        }
        if (req != PICK_FILE) {
            return;
        }
        try {
            InputStream in = getContentResolver().openInputStream(data.getData());
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            in.close();
            final String json = bo.toString("UTF-8");
            // Nothing is written until he says so, and the question says what it replaces.
            final int now = db.allExpenses().size();
            new Dialogs.ThemedBuilder(BackupActivity.this)
                    .setTitle(R.string.restore_confirm_title)
                    .setMessage(getString(R.string.restore_confirm_body,
                            Fmt.digits(String.valueOf(now))))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.restore_confirm_go, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            restore(json);
                        }
                    })
                    .show();
            return;
        } catch (Throwable t) {
            show("مقدرناش نقرا الملف: " + t.getMessage());
        }
    }

    private void restore(String json) {
        try {
            int rows = Backup.restore(db, json);
            String v = Backup.verify(db, json);
            note("last-import.txt", v);
            show("رجعت " + rows + " صف\n" + v);
        } catch (Throwable t) {
            show("مقدرناش نرجّع النسخة: " + t.getMessage());
        }
    }
}
