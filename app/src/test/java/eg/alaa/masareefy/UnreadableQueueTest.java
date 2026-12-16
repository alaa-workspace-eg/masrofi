package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/** The queue of messages the templates could not read: kept, deduplicated, and cleared by him. */
@RunWith(RobolectricTestRunner.class)
public class UnreadableQueueTest {

    private final Application app = RuntimeEnvironment.getApplication();

    /** A bank wording no template knows, but unmistakably money. */
    private static String unknownBank() {
        return "حسابك اتسحب منه ٢٥٠ جنيه يوم ٥ ديسمبر، رصيدك بعد العملية ١٠٠٠ جنيه";
    }

    @Test
    public void aMoneyShapedMessageTheTemplatesCannotReadIsKeptNotDropped() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            assertEquals(0, db.unreadableCount());
            SmsIngest.storeStatus(app, db, null, "CIB", unknownBank(), 1800000000000L, true);
            assertEquals(1, db.unreadableCount());
            List<Unreadable> items = db.unreadable();
            assertEquals("CIB", items.get(0).sender);
            assertEquals(1800000000000L, items.get(0).receivedAt);
            assertTrue(items.get(0).body.contains("اتسحب"));
        } finally {
            db.close();
        }
    }

    @Test
    public void aMessageWithNoMoneyInItIsNotQueued() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            SmsIngest.storeStatus(app, db, null, "CIB", "عميلنا العزيز، تم تحديث بيانات حسابك.",
                    1800000000000L, true);
            assertEquals(0, db.unreadableCount());
        } finally {
            db.close();
        }
    }

    @Test
    public void anOperatorAdvertIsNeverQueued() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            SmsIngest.storeStatus(app, db, null, "Vodafone",
                    "باقتك خلصت، جدد باقتك بـ٥٠ جنيه واستمتع بعرض جديد", 1800000000000L, true);
            assertEquals(0, db.unreadableCount());
        } finally {
            db.close();
        }
    }

    @Test
    public void theSameMessageIsNotQueuedTwice() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            SmsIngest.storeStatus(app, db, null, "CIB", unknownBank(), 1800000000000L, true);
            SmsIngest.storeStatus(app, db, null, "CIB", unknownBank(), 1800000000000L, true);
            assertEquals(1, db.unreadableCount());
        } finally {
            db.close();
        }
    }

    @Test
    public void aNewerMessageSortsFirstAndEachOneCanBeCleared() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            SmsIngest.storeStatus(app, db, null, "CIB", unknownBank(), 1000L, true);
            SmsIngest.storeStatus(app, db, null, "CIB", unknownBank() + " رقم ٢", 2000L, true);
            List<Unreadable> items = db.unreadable();
            assertEquals(2, items.size());
            assertEquals(2000L, items.get(0).receivedAt);
            db.dismissUnreadable(items.get(0).id);
            assertEquals(1, db.unreadableCount());
            assertEquals(1000L, db.unreadable().get(0).receivedAt);
        } finally {
            db.close();
        }
    }

    @Test
    public void aMessageItCanReadNeverEntersTheQueue() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            String body = "Your account ending with ********1234 is debited with amount EGP 250.00 "
                    + "on 05-12-2026. Available balance EGP 1000.00";
            assertNotEquals(SmsIngest.UNPARSED,
                    SmsIngest.storeStatus(app, db, null, "CIB", body, 1800000000000L, true));
            assertEquals(0, db.unreadableCount());
        } finally {
            db.close();
        }
    }
}
