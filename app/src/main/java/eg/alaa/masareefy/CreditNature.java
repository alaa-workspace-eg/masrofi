package eg.alaa.masareefy;

import android.app.Activity;
import java.util.function.Consumer;

/** A credit's ledger meaning comes from the user's choice, not the SMS wording or amount. */
enum CreditNature {
    SALARY("مرتب", "salary_reviewed", "راتب"),
    PERSON("تحويل من حد", "credit_from_person", "دخل آخر"),
    REFUND("استرداد فلوس مصروف", "refund", "مرتجع"),
    LOAN("قرض خدته", "loan_proceeds", "قرض"),
    SALE("بيع حاجة", "sale_proceeds", "دخل آخر"),
    OWN("تحويل بين حساباتك", "transfer", "تحويلات");

    final String label, kind, category;
    CreditNature(String label, String kind, String category) {
        this.label = label; this.kind = kind; this.category = category;
    }

    static void choose(Activity owner, Consumer<CreditNature> onChoice) {
        CreditNature[] choices = values();
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) labels[i] = choices[i].label;
        new Dialogs.ThemedBuilder(owner).setTitle("إيه طبيعة الإيداع؟")
                .setItems(labels, (dialog, which) -> onChoice.accept(choices[which]))
                .setNegativeButton(R.string.cancel, null).show();
    }
}
