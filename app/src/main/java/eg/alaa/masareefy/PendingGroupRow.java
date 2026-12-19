package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The row that stands for one merchant in the queue: who it is, how many messages are waiting, and
 * what they add up to. Tapping it opens that merchant's messages.
 *
 * Built with its direction set explicitly, because a row whose name is Latin ("AMAZON EG") inside an
 * Arabic screen puts the name on the wrong side unless the row itself says which way it reads.
 */
final class PendingGroupRow {

    private PendingGroupRow() {
    }

    static View make(final Activity owner, final PendingGroups.Group g, final Runnable after) {
        LinearLayout row = new LinearLayout(owner);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_card);
        int pad = dp(owner, 14);
        row.setPadding(dp(owner, 18), pad, dp(owner, 18), pad);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout block = new LinearLayout(owner);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        block.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(owner);
        name.setText(g.label);
        name.setTextSize(15);
        name.setTextColor(owner.getResources().getColor(R.color.ink_text));
        // The name is whatever the bank wrote: Arabic, Latin, or both in one line. The row's own
        // direction decides the side it sits on, and the text's own direction decides how it reads.
        name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        name.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        Fonts.markBold(name);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        block.addView(name);

        TextView sub = new TextView(owner);
        String count = owner.getString(R.string.pending_group_count,
                Fmt.digits(String.valueOf(g.count)));
        String total = Fmt.money(g.totalCents) + " " + owner.getString(R.string.egp);
        String line = count + " · " + total;
        if (g.confirmed > 0) {
            line = line + " · " + owner.getString(R.string.pending_group_confirmed,
                    Fmt.digits(String.valueOf(g.confirmed)));
        }
        if (g.mismatched > 0) {
            // The message carries the balance after the movement and it does not add up. He sees
            // that on the row before he confirms anything.
            line = line + " · " + owner.getString(R.string.pending_group_mismatch,
                    Fmt.digits(String.valueOf(g.mismatched)));
        }
        sub.setText(line);
        sub.setTextSize(11);
        sub.setTextColor(owner.getResources().getColor(R.color.muted));
        sub.setTextDirection(View.TEXT_DIRECTION_RTL);
        sub.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        sub.setPadding(0, dp(owner, 3), 0, 0);
        block.addView(sub);
        row.addView(block);

        TextView chevron = new TextView(owner);
        chevron.setText("\u2039");
        chevron.setTextSize(20);
        chevron.setTextColor(owner.getResources().getColor(R.color.muted));
        // A bare chevron takes the direction of its neighbours and mirrors: LTR keeps it pointing
        // the way this app's other chevrons point.
        chevron.setTextDirection(View.TEXT_DIRECTION_LTR);
        chevron.setPadding(dp(owner, 10), 0, 0, 0);
        row.addView(chevron);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(owner, PendingGroupActivity.class);
                i.putExtra(PendingGroupActivity.EXTRA_KEY, g.key);
                owner.startActivity(i);
            }
        });
        return row;
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
