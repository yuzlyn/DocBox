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
import java.util.Map;
import java.util.Set;
import org.jetbrains.uast.UBlockExpression;
import org.jetbrains.uast.UCallExpression;
import org.jetbrains.uast.UElement;
import org.jetbrains.uast.UExpression;
import org.jetbrains.uast.ULambdaExpression;
import org.jetbrains.uast.ULiteralExpression;
import org.jetbrains.uast.UMethod;
import org.jetbrains.uast.UVariable;
import org.jetbrains.uast.visitor.AbstractUastVisitor;

/**
 * Check the interaction's own modifier or page boundary, not unrelated animations on the screen.
 */
public final class InteractionMotionDetector extends Detector implements SourceCodeScanner {
  private static final Implementation SOURCE =
      new Implementation(InteractionMotionDetector.class, Scope.JAVA_FILE_SCOPE);
  static final Issue FEEDBACK =
      Issue.create(
          "MissingInteractionMotion",
          "互動缺少動效回饋",
          "點擊、長按、切換與選取應保留 Compose 或 Mochi 回饋。關閉 indication 時需接入共用按壓動效。",
          Category.USABILITY,
          7,
          Severity.ERROR,
          SOURCE);
  static final Issue PAGE =
      Issue.create(
          "MissingPageMotion",
          "切換頁面時直接替換內容",
          "整頁切換應走 AppNavHost 或以 MochiBlurCrossfade、AnimatedContent 包住切換狀態。key 重建不能提供返回動效。",
          Category.USABILITY,
          7,
          Severity.ERROR,
          SOURCE);
  static final Issue REUSE =
      Issue.create(
          "ReuseAppNavigation",
          "繞過共用導覽元件",
          "請重用專案的 Mochi 導覽封裝，保留預測性返回、焦點管理與卡片轉場。",
          Category.CORRECTNESS,
          7,
          Severity.ERROR,
          SOURCE);
  private static final Set<String> TAPS =
      Set.of("clickable", "combinedClickable", "selectable", "toggleable", "triStateToggleable");
  private static final Set<String> PAGES =
      Set.of(
          "HomeGrid",
          "LazyVerticalGrid",
          "LazyVerticalStaggeredGrid",
          "HorizontalPager",
          "VerticalPager");
  private static final Map<String, String> SHARED =
      Map.of(
          "MochiNavHost",
          "AppNavHost",
          "rememberMochiNavigator",
          "rememberAppNavigator",
          "mochiNavSource",
          "noteSource");

  @Override
  public List<Class<? extends UElement>> getApplicableUastTypes() {
    return List.of(UCallExpression.class);
  }

  private static String name(UCallExpression call) {
    var id = call.getMethodIdentifier();
    return id == null ? "" : id.getName();
  }

  private static UExpression argument(UCallExpression call, PsiMethod method, String parameter) {
    var parameters = method.getParameterList().getParameters();
    for (int i = 0; i < parameters.length; i++)
      if (parameter.equals(parameters[i].getName())) return call.getArgumentForParameter(i);
    return null;
  }

  private static UMethod enclosingMethod(UElement element) {
    for (var p = element.getUastParent(); p != null; p = p.getUastParent())
      if (p instanceof UMethod m) return m;
    return null;
  }

  @Override
  public UElementHandler createUastHandler(JavaContext context) {
    return new UElementHandler() {
      @Override
      public void visitCallExpression(UCallExpression call) {
        String n = name(call);
        if (!TAPS.contains(n)
            && !SHARED.containsKey(n)
            && !n.equals("key")
            && !n.equals("FolderCard")) return;
        var method = call.resolve();
        if (method == null || method.getContainingClass() == null) return;
        String owner = method.getContainingClass().getQualifiedName();
        if (owner == null) return;
        if (owner.startsWith("ui.feice.mochi.navigation.") && SHARED.containsKey(n)) {
          var enclosing = enclosingMethod(call);
          String wrapper = SHARED.get(n);
          if (enclosing == null
              || !wrapper.equals(enclosing.getName())
              || !context.getUastFile().getPackageName().equals("com.yuzlyn.mdeditor.ui.component"))
            context.report(REUSE, call, context.getNameLocation(call), "請改用共用的 " + wrapper + "。");
        } else if (owner.startsWith("androidx.compose.foundation.") && TAPS.contains(n)) {
          var indication = argument(call, method, "indication");
          if (indication instanceof ULiteralExpression literal
              && literal.getValue() == null
              && !hasFeedback(call))
            context.report(
                FEEDBACK,
                call,
                context.getNameLocation(call),
                "請保留預設 indication，或在同一個 Modifier 使用 pressRipple、mochiPressDeform 或 settingSurface。");
        } else if (n.equals("key") && owner.startsWith("androidx.compose.runtime.")) {
          checkPageKey(context, call);
        } else if (n.equals("FolderCard") && owner.startsWith("com.yuzlyn.mdeditor.ui.")) {
          var enclosing = enclosingMethod(call);
          if (enclosing != null
              && enclosing.getName().equals("LibraryScreen")
              && !hasCall(argument(call, method, "modifier"), "noteSource"))
            context.report(
                PAGE,
                call,
                context.getNameLocation(call),
                "資料夾卡片須用 noteSource 登記來源，交由 Mochi 導覽展開與收回。");
        }
      }
    };
  }

  private static boolean hasCall(UElement element, String expected) {
    if (element == null) return false;
    class Match extends AbstractUastVisitor {
      boolean found;

      @Override
      public boolean visitCallExpression(UCallExpression c) {
        found |= expected.equals(name(c));
        return found;
      }
    }
    Match match = new Match();
    element.accept(match);
    return match.found;
  }

  private static boolean hasFeedback(UCallExpression tap) {
    // Stop at the first containing composable. An animated sibling or an onClick body cannot supply
    // press feedback.
    UElement chain = tap;
    for (UElement p = tap.getUastParent(); p != null; p = p.getUastParent()) {
      if (p instanceof UCallExpression
          || p instanceof UBlockExpression
          || p instanceof UVariable
          || p instanceof ULambdaExpression
          || p instanceof UMethod) break;
      chain = p;
    }
    class Feedback extends AbstractUastVisitor {
      boolean press, full, background;

      @Override
      public boolean visitLambdaExpression(ULambdaExpression expression) {
        return true;
      }

      @Override
      public boolean visitCallExpression(UCallExpression c) {
        switch (name(c)) {
          case "pressRipple", "mochiPressDeform", "settingSurface", "indication" -> press = true;
          case "fillMaxSize" -> full = true;
          case "background" -> background = true;
        }
        return c == tap;
      }
    }
    Feedback f = new Feedback();
    chain.accept(f);
    if (f.press) return true;
    // The dismissal animation belongs to the whole scrim or dialog, never the individual buttons
    // inside.
    if (f.full && f.background) {
      for (var p = tap.getUastParent();
          p != null && !(p instanceof UMethod);
          p = p.getUastParent()) {
        if (p instanceof UCallExpression c
            && (name(c).equals("AnimatedVisibility") || name(c).equals("Dialog"))) return true;
      }
    }
    return false;
  }

  private static void checkPageKey(JavaContext context, UCallExpression key) {
    class Content extends AbstractUastVisitor {
      boolean page, appear;

      @Override
      public boolean visitCallExpression(UCallExpression c) {
        String n = name(c);
        page |=
            PAGES.contains(n)
                || n.endsWith("Screen")
                || ((n.equals("LazyColumn") || n.equals("LazyRow"))
                    && hasCall(
                        c.getValueArguments().stream()
                            .filter(a -> !(a instanceof ULambdaExpression))
                            .findFirst()
                            .orElse(null),
                        "fillMaxSize"));
        appear |= n.equals("Appear");
        return false;
      }
    }
    var content = new Content();
    key.accept(content);
    if (!content.page) return;
    // The surrounding AppNavHost already animates each document route. A URI only scopes its state.
    var method = enclosingMethod(key);
    if (method != null
        && method.getName().equals("ImmersiveDestination")
        && key.getValueArguments().get(0).asSourceString().equals("key.uri")) return;
    // Sorting replays an actual entrance effect without changing the page.
    var args = key.getValueArguments();
    if (content.appear && args.size() == 2 && args.get(0).asSourceString().endsWith("Generation"))
      return;
    context.report(
        PAGE,
        key,
        context.getNameLocation(key),
        "請用 AppNavHost、MochiBlurCrossfade 或 AnimatedContent 切換頁面，避免用 key 直接重建整頁。");
  }
}
