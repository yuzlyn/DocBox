package com.yuzlyn.docbox.lint;

import com.android.tools.lint.client.api.UElementHandler;
import com.android.tools.lint.detector.api.Category;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Implementation;
import com.android.tools.lint.detector.api.Issue;
import com.android.tools.lint.detector.api.JavaContext;
import com.android.tools.lint.detector.api.Scope;
import com.android.tools.lint.detector.api.Severity;
import com.android.tools.lint.detector.api.SourceCodeScanner;
import com.intellij.psi.PsiMethod;
import java.util.List;
import org.jetbrains.uast.UCallExpression;
import org.jetbrains.uast.UElement;
import org.jetbrains.uast.UExpression;
import org.jetbrains.uast.ULiteralExpression;
import org.jetbrains.uast.UMethod;
import org.jetbrains.uast.visitor.AbstractUastVisitor;

/** Keep the bar in the same scrolling container as the page it controls. */
public final class TopBarScrollDetector extends Detector implements SourceCodeScanner {
    static final Issue ISSUE = Issue.create("InconsistentTopBarScroll", "頂欄未跟隨內容捲動",
            "筆記、筆記本與書庫共用 ScrollingHomeBar。其他頁面的頂欄用 AppScaffold 或 ScrollingScaffold，"
                    + "傳入內容的捲動位置，並將完整欄高放進可捲動的內容內。",
            Category.CORRECTNESS, 7, Severity.ERROR,
            new Implementation(TopBarScrollDetector.class, Scope.JAVA_FILE_SCOPE));

    private static final String UI = "com.yuzlyn.mdeditor.ui.";
    private static final String HOME = UI + "component.HomeChromeKt";
    private static final String SCAFFOLD = UI + "theme.AppScaffoldKt";

    @Override public List<String> getApplicableMethodNames() {
        return List.of("HomeTopBar", "SelectionTopBar", "StatsHeader", "SearchList", "MochiTitleBar",
                "AppScaffold", "ScrollingHomeBar");
    }

    @Override public void visitMethodCall(JavaContext context, UCallExpression call, PsiMethod method) {
        if (method.getContainingClass() == null) return;
        String owner = method.getContainingClass().getQualifiedName();
        String name = method.getName();
        if (HOME.equals(owner)) {
            if (name.equals("ScrollingHomeBar")) {
                if (isNull(argument(call, method, "grid"))) {
                    report(context, call, "請傳入當前排版的網格狀態");
                }
            } else if (!inside(call, HOME, "ScrollingHomeBar")) {
                report(context, call, "請將首頁頂欄放進 ScrollingHomeBar，綁定當前排版的網格");
            }
        } else if (SCAFFOLD.equals(owner) && name.equals("AppScaffold")) {
            if (!isNull(argument(call, method, "title")) && isNull(argument(call, method, "scrollOffset"))) {
                report(context, call, "請為標題列傳入內容的 scrollOffset");
            }
        } else if (((UI + "stats.StatsScreenKt").equals(owner) || (UI + "screen.SearchScreenKt").equals(owner)
                || "ui.feice.mochi.navigation.MochiTitleBarKt".equals(owner)) && !inside(call, SCAFFOLD, "ScrollingScaffold")) {
            report(context, call, "請使用 ScrollingScaffold 讓頂欄與內容一起捲動");
        }
    }

    // Check the implementation too. Wrapping a fixed toolbar in a renamed Box would pass call-site checks.
    @Override public List<Class<? extends UElement>> getApplicableUastTypes() { return List.of(UMethod.class); }

    @Override public UElementHandler createUastHandler(JavaContext context) {
        return new UElementHandler() {
            @Override public void visitMethod(UMethod method) {
                if (!("ScrollingHomeBar".equals(method.getName()) && context.getEvaluator().isMemberInClass(method, HOME))
                        && !("ScrollingScaffold".equals(method.getName()) && context.getEvaluator().isMemberInClass(method, SCAFFOLD))) return;
                class Check extends AbstractUastVisitor {
                    boolean found;
                    @Override public boolean visitCallExpression(UCallExpression call) {
                        if ("collapseTopBar".equals(call.getMethodName()) && belongsTo(call, SCAFFOLD)) found = true;
                        return found;
                    }
                }
                Check check = new Check();
                method.accept(check);
                if (!check.found) report(context, method, "請在頂欄圖層套用 collapseTopBar");
            }
        };
    }

    private static boolean belongsTo(UCallExpression call, String owner) {
        PsiMethod method = call.resolve();
        return method != null && method.getContainingClass() != null && owner.equals(method.getContainingClass().getQualifiedName());
    }

    private static boolean inside(UElement node, String owner, String name) {
        for (UElement p = node.getUastParent(); p != null; p = p.getUastParent()) {
            if (p instanceof UCallExpression call && name.equals(call.getMethodName()) && belongsTo(call, owner)) return true;
        }
        return false;
    }

    private static UExpression argument(UCallExpression call, PsiMethod method, String name) {
        var parameters = method.getParameterList().getParameters();
        for (int i = 0; i < parameters.length; i++) {
            if (name.equals(parameters[i].getName())) return call.getArgumentForParameter(i);
        }
        return null;
    }

    private static boolean isNull(UExpression value) {
        return value == null || value instanceof ULiteralExpression literal && literal.getValue() == null;
    }

    private static void report(JavaContext context, UElement node, String message) {
        context.report(ISSUE, node, context.getNameLocation(node), message);
    }
}
