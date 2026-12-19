package eg.alaa.lint;

import com.android.tools.lint.detector.api.Category;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Implementation;
import com.android.tools.lint.detector.api.Issue;
import com.android.tools.lint.detector.api.JavaContext;
import com.android.tools.lint.detector.api.Scope;
import com.android.tools.lint.detector.api.Severity;

import java.util.Arrays;
import java.util.List;

import org.jetbrains.uast.UCallExpression;
import com.intellij.psi.PsiMethod;

/**
 * Money is piastres in a long, and it is read with BigDecimal.
 *
 * The rule exists because of a real defect: a bank message wrote 2,500.10 with the Arabic
 * thousands separator, the number was read as a float-ish string, and the whole movement vanished.
 * A float cannot hold every piastre, and a decimal read loses the exact figure the ledger is
 * built on.
 */
public class MoneyAsFloatDetector extends Detector implements Detector.UastScanner {

    public static final Issue ISSUE = Issue.create(
            "MoneyAsFloat",
            "Money read as a floating point number",
            "Amounts are whole piastres in a long, and text is read with BigDecimal. "
                    + "Double.parseDouble and Float.parseFloat lose piastres, and a figure that "
                    + "is off by one piastre is a figure he cannot trust.",
            Category.CORRECTNESS,
            9,
            Severity.ERROR,
            new Implementation(MoneyAsFloatDetector.class, Scope.JAVA_FILE_SCOPE));

    @Override
    public List<String> getApplicableMethodNames() {
        return Arrays.asList("parseDouble", "parseFloat");
    }

    @Override
    public void visitMethodCall(JavaContext context, UCallExpression node, PsiMethod method) {
        context.report(ISSUE, node, context.getLocation(node),
                "Money is piastres in a long: read it with BigDecimal, not a float.");
    }
}
