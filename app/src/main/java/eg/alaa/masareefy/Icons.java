package eg.alaa.masareefy;

public final class Icons {

    private Icons() {
    }

    /** Emoji offered when creating or editing a category. */
    public static final String[] CHOICES = {
            "🛒", "🍔", "🚌", "⛽", "🧾", "🛍️", "🎬", "🩺",
            "🎓", "🧳", "📺", "💼", "🔁", "⚙️", "🏠", "💊",
            "☕", "🎁", "🐾", "👶", "💡", "📱", "✈️", "🏷️"
    };

    /** Swatches offered when creating or editing a category. */
    public static final int[] COLORS = {
            0xFF43D68B, 0xFFF4C21B, 0xFFFF8A65, 0xFFF06292,
            0xFFB47CFF, 0xFF4FA8F5, 0xFF64D2C0, 0xFFE57373,
            0xFF9FA8DA, 0xFF81C784, 0xFFA1887F, 0xFF90A4AE
    };

    /** Icon key for a category name. Falls back to a neutral icon. */
    public static String keyFor(String name) {
        String n = name == null ? "" : name.trim();
        if (n.contains("بقالة") || n.contains("سوبر")) return "grocery";
        if (n.contains("اكل") || n.contains("أكل") || n.contains("طعام") || n.contains("مطاعم")) return "food";
        if (n.contains("مواصلات") || n.contains("نقل")) return "transport";
        if (n.contains("بنزين") || n.contains("وقود")) return "fuel";
        if (n.contains("فاتور") || n.contains("فوات") || n.contains("فترة")) return "bill";
        if (n.contains("صحة") || n.contains("صحه") || n.contains("دواء")) return "health";
        if (n.contains("تعليم") || n.contains("دراس")) return "education";
        if (n.contains("تسوق") || n.contains("شراء")) return "shopping";
        if (n.contains("ترفيه") || n.contains("سينما")) return "fun";
        if (n.contains("هدايا") || n.contains("هدية")) return "gift";
        if (n.contains("سفر") || n.contains("طيران") || n.contains("رحل")) return "travel";
        if (n.contains("اشتراك")) return "subs";
        if (n.contains("تحويل")) return "transfer";
        if (n.contains("استثمار")) return "invest";
        if (n.contains("عمل")) return "work";
        if (n.contains("راتب") || n.contains("مرتب")) return "salary";
        if (n.contains("ايجار") || n.contains("إيجار") || n.contains("سكن")) return "home";
        return "other";
    }

    /** Vector icon drawable for a category name. */
    public static int resFor(android.content.Context c, String name) {
        int id = c.getResources().getIdentifier("ic_" + keyFor(name), "drawable", c.getPackageName());
        if (id != 0) return id;
        return c.getResources().getIdentifier("ic_other", "drawable", c.getPackageName());
    }

    /** Small vector icon tinted with the category colour, for chips and rows. */
    public static android.graphics.drawable.Drawable tinted(android.content.Context c, String name, int color, int sizeDp) {
        android.graphics.drawable.Drawable d = c.getResources().getDrawable(resFor(c, name), c.getTheme()).mutate();
        d.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        float den = c.getResources().getDisplayMetrics().density;
        int s = (int) (sizeDp * den + 0.5f);
        d.setBounds(0, 0, s, s);
        return d;
    }
}
