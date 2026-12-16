package eg.alaa.masareefy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.HashMap;
import java.util.Map;

public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null
                    || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
                return;
            }
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (parts == null) {
                return;
            }
            Map<String, StringBuilder> bodies = new HashMap<String, StringBuilder>();
            Map<String, Long> times = new HashMap<String, Long>();
            for (int i = 0; i < parts.length; i++) {
                SmsMessage m = parts[i];
                if (m == null) {
                    continue;
                }
                String addr = m.getOriginatingAddress();
                if (addr == null) {
                    addr = "";
                }
                StringBuilder sb = bodies.get(addr);
                if (sb == null) {
                    sb = new StringBuilder();
                    bodies.put(addr, sb);
                }
                String part = m.getMessageBody();
                if (part != null) {
                    sb.append(part);
                }
                Long t = times.get(addr);
                long ts = m.getTimestampMillis();
                if (t == null || ts < t.longValue()) {
                    times.put(addr, Long.valueOf(ts));
                }
            }
            for (Map.Entry<String, StringBuilder> e : bodies.entrySet()) {
                Long t = times.get(e.getKey());
                long when = t == null ? System.currentTimeMillis() : t.longValue();
                boolean stored = SmsIngest.store(context, null, null, e.getKey(),
                        e.getValue().toString(), when);
                // No sender, no body, no amount: a bank message must never reach Logcat.
                android.util.Log.i("MasrofiSms", "message handled, stored=" + stored);
            }
        } catch (Throwable t) {
            // A malformed broadcast must never crash the app, but it must not vanish either.
            android.util.Log.e("MasrofiSms", "receiver failed: " + t.getClass().getSimpleName());
        }
    }
}
