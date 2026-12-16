package eg.alaa.masareefy;

import java.util.Locale;

/**
 * Messages that must never become a transaction. Two families, both learned from his own inbox:
 *
 * 1. Security and setup messages: one-time codes, card activation, choosing a PIN, a card added to
 *    a wallet, a card cancelled, and the bank's fraud warnings. They name his card and sometimes
 *    carry a number, so a rule that trusts digits would book them.
 * 2. Adverts: cashback offers, bundle renewals, deposit and certificate rates. They are full of
 *    currency words and big numbers, which is exactly what a naive amount rule books as spending.
 *
 * The distinction that keeps real messages safe: an advert says "you could win" or "up to", while
 * a transaction says what already happened. A cashback he actually won is not an advert, so it is
 * left to the parser and, if the wording is new, to the queue he reviews.
 */
final class SmsNoise {

    private SmsNoise() {
    }

    /** One-time codes, activation, PINs, wallet setup, cancellations and fraud warnings. */
    private static final String[] NEVER = {
            "otp", "one time password", "one-time password", "verification code", "token",
            "رمز التحقق", "كود التحقق", "رمز التفعيل", "كود التفعيل", "كلمة المرور لمرة",
            "تم تفعيل بطاقتك", "اختيار الرقم السري", "اختيار رقم سري", "رقم سري لبطاقتك",
            "تم اختيار رقم سري", "تم إضافة بطاقتك", "تم حذف بطاقتك", "تم الغاء بطاقتك",
            "تم إلغاء بطاقتك", "لن يطلب منك", "لا تشارك", "لا تسلم بطاقتك", "سرقة البيانات",
            "حماية حساباتك من الاحتيال", "الرقم السري لماكينة", "صالح للاستخدام لمرة واحدة",
            "الرقم السري صالح"
    };

    /** Words that belong to an offer and never to a completed transaction. */
    private static final String[] OFFER = {
            "هدايا", "فرصة", "فرصتك", "احصل على", "استمتع", "عائد", "وديعة", "شهادة",
            "باقة", "باقتك", "جدد", "عرض", "عروض", "متفوتش", "اربط", "قرض", "تمويل",
            "استفيد", "اشترك", "سجل دلوقتي", "اضغط هنا", "كاش باك مضمون", "حول فلوس",
            "اشتري باقة", "اطلب", "ليك", "كاش ديلز"
    };

    /**
     * The bank says the operation did not happen. His own inbox has two of these: a transfer that
     * was not carried out over the instant network and whose amount was returned, and a card
     * transaction the merchant refused. Both name an amount and a card, so a rule that trusts the
     * amount books money that never left, or money that never arrived.
     */
    private static final String[] NOT_EXECUTED = {
            "لم يتم تنفيذ", "لم يتم خصم", "لم يتم اضافه", "لم يتم إضافة",
            "تم رفض المعاملة", "تم رفض العمليه", "تم رفض العملية",
            "لم تكتمل العملية", "فشل تنفيذ", "تم الغاء العملية", "تم إلغاء العملية",
            "عملية غير ناجحة"
    };

    static boolean neverATransaction(String body) {
        String low = body == null ? "" : body.toLowerCase(Locale.ROOT);
        for (int i = 0; i < NEVER.length; i++) {
            if (low.contains(NEVER[i])) {
                return true;
            }
        }
        return false;
    }

    /**
     * An offer, not a movement. "كاش باك" alone is not enough: "مبروك، كسبت ٥ جنيه كاش باك" is money
     * that actually arrived, while "كاش باك لحد ٥٠٠ جنيه" is bait.
     */
    static boolean advert(String body) {
        String low = body == null ? "" : body.toLowerCase(Locale.ROOT);
        for (int i = 0; i < OFFER.length; i++) {
            if (low.contains(OFFER[i])) {
                return true;
            }
        }
        if (low.contains("كسبت") && (low.contains("دقائق") || low.contains("وحدة")
                || low.contains("ميجابيتس") || low.contains("ميجابايت"))) {
            // A reward in minutes or megabytes is not money in his wallet.
            return true;
        }
        if (low.contains("كاش باك")) {
            boolean bait = low.contains("لحد") || low.contains("ممكن") || low.contains("أسبوعي")
                    || low.contains("اسبوعي") || low.contains("كل أسبوع") || low.contains("فرصة");
            if (bait) {
                return true;
            }
        }
        return false;
    }

    /** The bank's own words that the operation failed, so the amount never moved. */
    static boolean notExecuted(String body) {
        String low = body == null ? "" : body.toLowerCase(Locale.ROOT);
        for (int i = 0; i < NOT_EXECUTED.length; i++) {
            if (low.contains(NOT_EXECUTED[i])) {
                return true;
            }
        }
        return false;
    }

    /** Either family: never booked, never queued, never notified. */
    static boolean rejected(String body) {
        return neverATransaction(body) || advert(body) || notExecuted(body);
    }
}
