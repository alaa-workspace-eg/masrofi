package eg.alaa.masareefy;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Alert dialogs that match the app's dark navy surfaces instead of stock Material grey. */
public final class Dialogs {

    private Dialogs() {
    }

    public static class ThemedBuilder extends AlertDialog.Builder {
        private final boolean destructive;

        public ThemedBuilder(Context ctx) {
            this(ctx, false);
        }

        public ThemedBuilder(Context ctx, boolean destructive) {
            super(ctx, R.style.MasrofiDialog);
            this.destructive = destructive;
        }

        @Override
        public AlertDialog show() {
            final AlertDialog dlg = create();
            dlg.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override
                public void onShow(DialogInterface d) {
                    style(dlg, destructive);
                }
            });
            dlg.show();
            return dlg;
        }
    }

    /** Bundled font, dark surfaces, mint for normal actions, red only for destructive ones. */
    public static void style(AlertDialog dlg, boolean destructive) {
        if (dlg == null) {
            return;
        }
        Context ctx = dlg.getContext();
        View decor = dlg.getWindow() == null ? null : dlg.getWindow().getDecorView();
        if (decor != null) {
            Fonts.apply(decor);
        }
        int titleId = ctx.getResources().getIdentifier("alertTitle", "id", "android");
        if (titleId != 0) {
            TextView title = (TextView) dlg.findViewById(titleId);
            if (title != null) {
                title.setTextColor(ctx.getResources().getColor(R.color.ink_text));
                Fonts.markBold(title);
            }
        }
        TextView msg = (TextView) dlg.findViewById(android.R.id.message);
        if (msg != null) {
            msg.setTextColor(ctx.getResources().getColor(R.color.ink_text));
            msg.setLineSpacing(0f, 1.15f);
        }
        Button pos = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pos != null) {
            pos.setTextColor(ctx.getResources().getColor(destructive ? R.color.danger : R.color.accent));
            pos.setTypeface(Fonts.semi());
            pos.setAllCaps(false);
        }
        Button neg = dlg.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (neg != null) {
            neg.setTextColor(ctx.getResources().getColor(R.color.muted));
            neg.setTypeface(Fonts.regular());
            neg.setAllCaps(false);
        }
        Button neu = dlg.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neu != null) {
            neu.setTextColor(ctx.getResources().getColor(R.color.muted));
            neu.setTypeface(Fonts.regular());
            neu.setAllCaps(false);
        }
    }
}
