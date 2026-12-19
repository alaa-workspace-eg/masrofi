package eg.alaa.masareefy;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The middle bar slot must do something he can see.
 *
 * <p>It used to copy the month summary, show a toast and open the share sheet. On a phone with no
 * assistant installed that leaves the screen exactly as it was, so the button read as dead. Now it
 * puts the summary in a sheet first, and this proves the sheet is what appears.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
public class AssistantHandoffTest {

    private void collect(View v, List<String> out) {
        if (v instanceof TextView) {
            out.add(((TextView) v).getText().toString());
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), out);
            }
        }
    }

    @Test
    public void theMiddleSlotShowsTheSummaryOnScreen() {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Assistant.handoff(a);

        android.app.AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("pressing the middle slot put nothing on screen", dlg);
        List<String> texts = new ArrayList<String>();
        collect(dlg.getWindow().getDecorView(), texts);
        boolean hasTitle = false;
        for (int i = 0; i < texts.size(); i++) {
            if (texts.get(i).equals(a.getString(R.string.aura_sheet_title))) {
                hasTitle = true;
            }
        }
        assertTrue("the sheet does not carry the month summary title: " + texts, hasTitle);
    }

    /**
     * The same slot on a screen that draws the shared bar. The device walk reported «NO CHANGE»
     * here, so this settles whether the press reaches the code or the walk simply cannot see a
     * dialog window.
     */
    @Test
    public void theMiddleSlotOnTheQueueScreenOpensTheSameSheet() {
        Activity a = Robolectric.buildActivity(PendingActivity.class).setup().get();
        View aura = a.findViewById(R.id.nav_aura);
        assertNotNull("the queue screen has no middle slot", aura);
        aura.performClick();

        android.app.AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("the middle slot on the queue screen opened nothing", dlg);
        List<String> texts = new ArrayList<String>();
        collect(dlg.getWindow().getDecorView(), texts);
        boolean hasTitle = false;
        for (int i = 0; i < texts.size(); i++) {
            if (texts.get(i).equals(a.getString(R.string.aura_sheet_title))) {
                hasTitle = true;
            }
        }
        assertTrue("the sheet does not carry the month summary title: " + texts, hasTitle);
    }
}
