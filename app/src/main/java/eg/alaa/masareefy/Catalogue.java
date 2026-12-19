package eg.alaa.masareefy;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** The bundled list of platforms he can subscribe to, with the brand icons bundled alongside. */
public class Catalogue {

    public static class Item {
        public String name = "";
        public String abbr = "";
        public String category = "";
        /** Bundled brand icon drawable name, empty when the entry keeps its initial tile. */
        public String logo = "";
        /** Catalogue default so step two is prefilled; 0 when the price is left to him. */
        public long priceCents;
        public String cycle = "monthly";
    }

    public static class Group {
        public String id = "";
        public String name = "";
        public final List<Item> items = new ArrayList<Item>();
    }

    public static List<Group> load(Context ctx) {
        List<Group> out = new ArrayList<Group>();
        try {
            InputStream in = ctx.getAssets().open("catalogue.json");
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
            }
            in.close();
            JSONObject root = new JSONObject(new String(buf.toByteArray(), "UTF-8"));
            JSONArray cats = root.getJSONArray("categories");
            for (int i = 0; i < cats.length(); i++) {
                JSONObject c = cats.getJSONObject(i);
                Group g = new Group();
                g.id = c.optString("id");
                g.name = c.optString("name");
                JSONArray items = c.optJSONArray("items");
                for (int k = 0; items != null && k < items.length(); k++) {
                    JSONObject it = items.getJSONObject(k);
                    Item item = new Item();
                    item.name = it.optString("name");
                    item.abbr = it.optString("abbr");
                    item.category = g.name;
                    item.logo = it.optString("logo");
                    item.priceCents = Math.round(it.optDouble("price", 0) * 100);
                    item.cycle = it.optString("cycle", "monthly");
                    g.items.add(item);
                }
                out.add(g);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static int count(List<Group> groups) {
        int n = 0;
        for (int i = 0; i < groups.size(); i++) {
            n += groups.get(i).items.size();
        }
        return n;
    }

    public static Item custom(String name) {
        Item it = new Item();
        it.name = name;
        it.category = "";
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.length() == 0) {
            it.abbr = "؟";
        } else if (trimmed.length() > 1 && trimmed.charAt(0) < 128) {
            it.abbr = trimmed.substring(0, 2).toUpperCase();
        } else {
            // An Arabic name in a badge: two letters cut the word in half («في» out of «فيزا»),
            // so a short first word is kept whole and a long one gives its first letter.
            String firstWord = trimmed.split("\\s+")[0];
            it.abbr = firstWord.length() <= 4 ? firstWord : trimmed.substring(0, 1);
        }
        return it;
    }
}
