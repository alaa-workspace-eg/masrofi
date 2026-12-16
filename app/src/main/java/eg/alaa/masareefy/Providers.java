package eg.alaa.masareefy;

/**
 * The banks and wallets a person here actually keeps money in.
 *
 * <p>The logos are each provider's own app icon, taken from its Google Play listing, and they are
 * bundled only because this app is private. Nothing here is published. When a provider has no icon
 * the tile falls back to a plain glyph and the name, never to an empty square.
 */
public class Providers {

    public static class Provider {
        public final String slug;
        public final String name;
        public final String kind;

        Provider(String slug, String name, String kind) {
            this.slug = slug;
            this.name = name;
            this.kind = kind;
        }

        /** The bundled icon, or 0 when this provider has none and the caller should draw a glyph. */
        public int logoRes(android.content.Context c) {
            if (slug.length() == 0) {
                return 0;
            }
            return c.getResources().getIdentifier("logo_" + slug, "drawable", c.getPackageName());
        }
    }

    public static final Provider[] BANKS = {
            new Provider("cib", "CIB", "bank"),
            new Provider("banquemisr", "بنك مصر", "bank"),
            new Provider("nbe", "البنك الأهلي المصري", "bank"),
            new Provider("banqueducaire", "بنك القاهرة", "bank"),
            new Provider("qnb", "QNB الأهلي", "bank"),
            new Provider("alexbank", "بنك الإسكندرية", "bank"),
            new Provider("arabbank", "البنك العربي", "bank"),
            new Provider("aaib", "البنك العربي الأفريقي", "bank"),
            new Provider("hsbc", "HSBC", "bank"),
    };

    public static final Provider[] WALLETS = {
            new Provider("vodafonecash", "فودافون كاش", "wallet"),
            new Provider("etisalatcash", "اتصالات كاش", "wallet"),
            new Provider("orangecash", "أورنج كاش", "wallet"),
            new Provider("wepay", "WE Pay", "wallet"),
            new Provider("instapay", "إنستاباي", "wallet"),
    };

    /** The provider a saved account belongs to, or null when it was added under أخرى or by hand. */
    public static Provider bySlug(String slug) {
        if (slug == null || slug.length() == 0) {
            return null;
        }
        for (Provider p : BANKS) {
            if (p.slug.equals(slug)) {
                return p;
            }
        }
        for (Provider p : WALLETS) {
            if (p.slug.equals(slug)) {
                return p;
            }
        }
        return null;
    }

    private Providers() {
    }
}
