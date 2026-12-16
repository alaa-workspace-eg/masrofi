package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.XmlResourceParser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;

/**
 * The bottom bar exists twice: once in activity_main.xml for the home screen, and once in
 * nav_bar.xml, which every other screen inflates. They drifted apart once already, and the shared
 * copy ended up drawing white icons on a white bar, so the icons disappeared off home. This test
 * fails the moment they stop drawing the same five icons, or if a label comes back under the star.
 */
@RunWith(RobolectricTestRunner.class)
public class BottomBarConsistencyTest {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private List<Integer> iconDrawables(int layout) throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        XmlResourceParser p = c.getResources().getXml(layout);
        List<Integer> out = new ArrayList<Integer>();
        int event;
        while ((event = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "ImageView".equals(p.getName())) {
                out.add(p.getAttributeResourceValue(ANDROID_NS, "src", 0));
            }
        }
        return out;
    }

    private List<Integer> labelTexts(int layout) throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        XmlResourceParser p = c.getResources().getXml(layout);
        List<Integer> out = new ArrayList<Integer>();
        int event;
        while ((event = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "TextView".equals(p.getName())) {
                int text = p.getAttributeResourceValue(ANDROID_NS, "text", 0);
                if (text != 0) {
                    out.add(text);
                }
            }
        }
        return out;
    }

    @Test
    public void bothBarsDrawTheSameFiveIcons() throws Exception {
        List<Integer> home = iconDrawables(R.layout.activity_main);
        List<Integer> shared = iconDrawables(R.layout.nav_bar);
        assertEquals("the home bar should carry five icons", 5, home.size());
        assertEquals("the shared bar should carry five icons", 5, shared.size());
        for (int i = 0; i < home.size(); i++) {
            assertTrue("icon " + i + " on the home bar has no drawable", home.get(i) != 0);
            assertTrue("icon " + i + " on the shared bar has no drawable", shared.get(i) != 0);
        }
        assertEquals("the two bars must draw the same icons in the same order", home, shared);
    }

    @Test
    public void noLabelUnderTheStar() throws Exception {
        assertFalse("the home bar still labels the middle slot",
                labelTexts(R.layout.activity_main).contains(R.string.nav_aura));
        assertFalse("the shared bar still labels the middle slot",
                labelTexts(R.layout.nav_bar).contains(R.string.nav_aura));
    }

    @Test
    public void theFourLabelsAreStillThere() throws Exception {
        List<Integer> labels = labelTexts(R.layout.nav_bar);
        assertTrue(labels.contains(R.string.nav_home));
        assertTrue(labels.contains(R.string.nav_tx));
        assertTrue(labels.contains(R.string.nav_plan));
        assertTrue(labels.contains(R.string.nav_library));
        assertEquals("four labels, since the star has none", 4, labels.size());
    }
}
