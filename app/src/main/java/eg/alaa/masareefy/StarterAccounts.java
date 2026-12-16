package eg.alaa.masareefy;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local build setup for an empty ledger. Never modifies existing accounts. */
final class StarterAccounts {
    static void apply(Context context, ExpenseDb db) {
        if ("1".equals(db.setting("starter_accounts_checked", ""))) return;
        try (InputStream input = context.getAssets().open("starter-accounts.json")) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            for (int n; (n = input.read(chunk)) != -1;) {
                if (output.size() + n > 32768) return;
                output.write(chunk, 0, n);
            }
            JSONArray rows = new JSONArray(new String(output.toByteArray(), StandardCharsets.UTF_8));
            List<Account> accounts = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                Account a = new Account();
                a.name = row.getString("name").trim();
                a.kind = row.getString("kind");
                a.provider = row.optString("provider", "");
                if (a.name.isEmpty() || !(a.kind.equals("cash") || a.kind.equals("debit") || a.kind.equals("credit"))) return;
                accounts.add(a);
            }
            db.installStarterAccounts(accounts);
        } catch (IOException | org.json.JSONException ignored) {
            // The optional owner-specific asset is absent from ordinary builds.
        }
    }
}
