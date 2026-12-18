package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Shared pieces for the screens built in code, so a new screen looks like the older ones. */
public final class Ui {

    public static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    public static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    /** A dark page with the same padding and direction as every other screen. */
    public static LinearLayout page(Activity a) {
        ScrollView sc = new ScrollView(a);
        sc.setBackgroundColor(a.getResources().getColor(R.color.ink_bg));
        sc.setFillViewport(true);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(a, 16), dp(a, 12), dp(a, 16), dp(a, 28));
        sc.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));
        a.setContentView(sc);
        return root;
    }

    public static TextView title(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(22);
        t.setTextColor(c.getResources().getColor(R.color.ink_text));
        Fonts.markBold(t);
        return t;
    }

    public static TextView line(Context c, String text, float size, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    public static TextView muted(Context c, String text) {
        return line(c, text, 12, c.getResources().getColor(R.color.muted));
    }

    public static TextView strong(Context c, String text) {
        TextView t = line(c, text, 15, c.getResources().getColor(R.color.ink_text));
        Fonts.markBold(t);
        return t;
    }

    /**
     * A list for a dialog, laid out as rows instead of one block of text.
     *
     * <p>A "• name" line inside an Arabic sentence is a bidi trap: the marker is a neutral
     * character, so it lands on the left of the name and every row starts in a different place.
     * Here the marker is its own view on the start side of an RTL row, which puts it on the right
     * and lines the names up in one column.
     */
    public static View listBody(Context c, String intro, List<String> items, String tail) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(c, 18);
        box.setPadding(pad, dp(c, 8), pad, 0);
        if (intro != null && intro.length() > 0) {
            box.addView(muted(c, intro));
        }
        for (int i = 0; i < items.size(); i++) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, WRAP);
            rlp.topMargin = dp(c, 6);
            row.setLayoutParams(rlp);
            TextView dot = line(c, "\u2022", 13, c.getResources().getColor(R.color.accent));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(c, 14), WRAP);
            row.addView(dot, dlp);
            TextView name = line(c, items.get(i), 14, c.getResources().getColor(R.color.ink_text));
            // Every name starts at the same right edge as the marker, including the ones that
            // begin with Latin letters: without this they sit left-aligned in a wide box and the
            // column reads ragged even though the markers line up.
            name.setGravity(Gravity.START);
            name.setTextDirection(View.TEXT_DIRECTION_RTL);
            row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1f));
            box.addView(row);
        }
        if (tail != null && tail.length() > 0) {
            TextView t = muted(c, tail);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(MATCH, WRAP);
            tlp.topMargin = dp(c, 12);
            box.addView(t, tlp);
        }
        return box;
    }

    /** What a chooser does with the row he pressed. */
    public interface Picker {
        void pick(int which);
    }

    /**
     * A chooser whose options are rows the app draws itself.
     *
     * <p>AlertDialog's own item list (Builder.setItems) draws its rows blank inside this themed
     * dialog: the title, the message and the buttons come out, the list does not. Every chooser in
     * the app goes through here so there is one place to get it right, and a test can open them
     * all and read what is inside.
     */
    public static android.app.AlertDialog choose(Activity a, CharSequence title, CharSequence message,
                                                 List<String> labels, int selected, Picker onPick) {
        return choose(a, title, message, labels, selected, onPick, null, null);
    }

    public static android.app.AlertDialog choose(Activity a, CharSequence title, CharSequence message,
                                                 List<String> labels, int selected, final Picker onPick,
                                                 String extraLabel, final Runnable extra) {
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(a);
        if (title != null) {
            b.setTitle(title);
        }
        if (message != null && message.length() > 0) {
            b.setMessage(message);
        }
        final android.app.AlertDialog[] holder = new android.app.AlertDialog[1];
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(a, 16);
        rows.setPadding(pad, dp(a, 6), pad, dp(a, 6));
        for (int i = 0; i < labels.size(); i++) {
            final int which = i;
            rows.addView(choiceRow(a, labels.get(i), i == selected, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    if (onPick != null) {
                        onPick.pick(which);
                    }
                }
            }));
        }
        // A second route is one more row, not a button under the list: every option in these
        // dialogs is a row you can press anywhere on.
        if (extra != null) {
            rows.addView(choiceRow(a, extraLabel, true, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    extra.run();
                }
            }));
        }
        ScrollView scroller = new ScrollView(a);
        scroller.addView(rows);
        b.setView(scroller);
        b.setNegativeButton(R.string.cancel, null);
        holder[0] = b.show();
        return holder[0];
    }

    /** One pressable choice: a surface, the name, and a chevron pointing the way forward. */
    public static View choiceRow(Activity a, String label, boolean accent, View.OnClickListener click) {
        int pad = dp(a, 16);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_pill_soft);
        row.setPadding(pad, dp(a, 12), pad, dp(a, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(a, 8);
        row.setLayoutParams(lp);

        TextView name = new TextView(a);
        name.setText(label);
        name.setTextSize(15);
        name.setGravity(Gravity.START);
        name.setTextDirection(View.TEXT_DIRECTION_RTL);
        name.setTextColor(a.getResources().getColor(accent ? R.color.accent : R.color.ink_text));
        name.setTypeface(accent ? Fonts.semi() : Fonts.regular());
        row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView chevron = new TextView(a);
        // Left-pointing means forward here. Without LTR on the mark itself the bidi pass mirrors
        // it and it points the wrong way.
        chevron.setTextDirection(View.TEXT_DIRECTION_LTR);
        chevron.setText("\u2039");
        chevron.setTextSize(20);
        chevron.setTextColor(a.getResources().getColor(accent ? R.color.accent : R.color.muted));
        row.addView(chevron);

        row.setOnClickListener(click);
        return row;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.bg_card);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** Adds a child with a top margin, since LinearLayout has no gap of its own. */
    public static <T extends View> T add(LinearLayout parent, T child, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(parent.getContext(), topDp);
        parent.addView(child, lp);
        return child;
    }

    public static TextView primary(Context c, String text, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(c.getResources().getColor(R.color.ink_bg));
        t.setBackgroundResource(R.drawable.bg_button);
        Fonts.markBold(t);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        t.setOnClickListener(l);
        return t;
    }

    public static TextView ghost(Context c, String text, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(c.getResources().getColor(R.color.ink_text));
        t.setBackgroundResource(R.drawable.bg_ghost);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        t.setOnClickListener(l);
        return t;
    }

    /** A pill chip. Selected chips are filled in the accent colour. */
    public static TextView chip(Context c, String text, boolean on, int accent) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 18));
        d.setColor(on ? accent : 0xFFFFF6EC);
        d.setStroke(dp(c, 1), on ? accent : 0xFFEADFD2);
        t.setBackground(d);
        t.setTextColor(on ? 0xFF06101A : 0xFF8A7A6B);
        if (on) {
            Fonts.markBold(t);
        }
        return t;
    }

    public static EditText input(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(14);
        e.setTextColor(c.getResources().getColor(R.color.ink_text));
        e.setHintTextColor(c.getResources().getColor(R.color.muted));
        e.setBackgroundResource(R.drawable.bg_input);
        e.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        e.setTextDirection(android.view.View.TEXT_DIRECTION_RTL);
        e.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    /** The four-figure strip: values on top, labels under, thin dividers between. */
    public static LinearLayout figures(Context c, String[] values, String[] labels) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_hero);
        box.setPadding(dp(c, 8), dp(c, 14), dp(c, 8), dp(c, 14));
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                View div = new View(c);
                div.setBackgroundColor(0xFF1F4763);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(c, 1), MATCH);
                dl.topMargin = dp(c, 4);
                dl.bottomMargin = dp(c, 4);
                box.addView(div, dl);
            }
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            TextView v = new TextView(c);
            v.setText(values[i]);
            v.setTextSize(16);
            v.setGravity(Gravity.CENTER);
            MoneyColor.set(v, R.color.ink_text);
            Fonts.markBold(v);
            TextView lb = new TextView(c);
            lb.setText(labels[i]);
            lb.setTextSize(11);
            lb.setGravity(Gravity.CENTER);
            lb.setTextColor(c.getResources().getColor(R.color.muted));
            cell.addView(v);
            cell.addView(lb);
            box.addView(cell, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        return box;
    }

    /** A horizontal wrapping strip of chips; the caller rebuilds it when the selection changes. */
    public static LinearLayout strip(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    public static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    /** A settings-style row: title on the right, optional value on the left, tap to open. */
    public static LinearLayout rowItem(Context c, String title, String value,
                                       View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_row);
        row.setPadding(dp(c, 14), dp(c, 16), dp(c, 14), dp(c, 16));
        TextView t = strong(c, title);
        row.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        if (value != null && value.length() > 0) {
            row.addView(muted(c, value));
        }
        if (l != null) {
            row.setOnClickListener(l);
        }
        return row;
    }

    /**
     * The same bottom bar the home screen has, for the screens that live behind the library.
     * Without it those screens dead-end: the only way back is the system back button.
     */
    public static void navBar(final Activity a, String current) {
        final ViewGroup content = (ViewGroup) a.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        final LinearLayout bar = (LinearLayout) View.inflate(a, R.layout.nav_bar, null);
        // The bar lives in the activity's content frame, not in the screen's own root, so it does
        // not inherit the RTL those roots set. Without this its first item lands on the left and
        // the bar reads mirrored against the home screen.
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        content.addView(bar, lp);
        // Five slots, the assistant in the middle: it hands the month summary to Instinct, which
        // is the only place the summary is any use.
        int[] items = {R.id.nav_home, R.id.nav_tx, R.id.nav_aura, R.id.nav_plan, R.id.nav_library};
        int[] labels = {R.id.nav_home_label, R.id.nav_tx_label, 0, R.id.nav_plan_label,
                R.id.nav_library_label};
        int[] icons = {R.id.nav_home_icon, R.id.nav_tx_icon, R.id.nav_aura_icon, R.id.nav_plan_icon,
                R.id.nav_library_icon};
        String[] keys = {"home", "tx", "assistant", "plan", "library"};
        for (int i = 0; i < items.length; i++) {
            final String key = keys[i];
            TextView label = labels[i] == 0 ? null : (TextView) bar.findViewById(labels[i]);
            if (label != null && key.equals(current)) {
                label.setTextColor(a.getResources().getColor(R.color.accent));
            }
            // Paint the icons here rather than trusting the colour baked into the drawable: the
            // shared bar once carried the old dark-theme icons, which are white and disappeared
            // on the white bar, and only the home screen's own copy of the bar looked right.
            ImageView icon = (ImageView) bar.findViewById(icons[i]);
            if (icon != null) {
                // The middle slot is the mark itself now, so it takes the accent colour like the
                // rest of the app's ink rather than the pale tint it carried on the old disc.
                icon.setColorFilter(a.getResources().getColor(
                        key.equals(current) ? R.color.accent : R.color.muted));
            }
            bar.findViewById(items[i]).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    navGo(a, key);
                }
            });
        }
        Fonts.apply(bar);
        bar.post(new Runnable() {
            @Override
            public void run() {
                if (content.getChildCount() < 2) {
                    return;
                }
                View root = content.getChildAt(0);
                root.setPadding(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(),
                        root.getPaddingBottom() + bar.getHeight());
            }
        });
    }

    private static void navGo(Activity a, String key) {
        if ("assistant".equals(key)) {
            Assistant.handoff(a);
            return;
        }
        if ("home".equals(key)) {
            Intent i = new Intent(a, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            a.startActivity(i);
            return;
        }
        Class<?> target;
        if ("tx".equals(key)) {
            target = TransactionsActivity.class;
        } else if ("plan".equals(key)) {
            target = PlanActivity.class;
        } else {
            target = LibraryActivity.class;
        }
        a.startActivity(new Intent(a, target));
    }
}
