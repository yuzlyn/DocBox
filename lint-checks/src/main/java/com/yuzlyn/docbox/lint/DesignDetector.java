package com.yuzlyn.docbox.lint;

import com.android.tools.lint.client.api.UElementHandler;
import com.android.tools.lint.detector.api.Category;
import com.android.tools.lint.detector.api.Implementation;
import com.android.tools.lint.detector.api.Issue;
import com.android.tools.lint.detector.api.JavaContext;
import com.android.tools.lint.detector.api.ResourceXmlDetector;
import com.android.tools.lint.detector.api.Scope;
import com.android.tools.lint.detector.api.Severity;
import com.android.tools.lint.detector.api.SourceCodeScanner;
import com.android.tools.lint.detector.api.XmlContext;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.uast.UCallExpression;
import org.jetbrains.uast.UElement;
import org.jetbrains.uast.UExpression;
import org.jetbrains.uast.ULiteralExpression;
import org.w3c.dom.Element;

/** Checks explicit visual choices. User-selected palettes and layout settings remain dynamic. */
public final class DesignDetector extends ResourceXmlDetector implements SourceCodeScanner {
  private static final Implementation SOURCE =
      new Implementation(DesignDetector.class, Scope.JAVA_FILE_SCOPE);
  static final Issue GRADIENT =
      Issue.create(
          "SurfaceGradient",
          "介面使用漸層",
          "請使用主題的單色表面。",
          Category.USABILITY,
          6,
          Severity.ERROR,
          new Implementation(
              DesignDetector.class,
              EnumSet.of(Scope.JAVA_FILE, Scope.RESOURCE_FILE),
              Scope.JAVA_FILE_SCOPE,
              Scope.RESOURCE_FILE_SCOPE));
  static final Issue COLOR = rule("LiteralUiColor", "畫面寫死配色", "請使用主題色或共用的固定色票。");
  static final Issue MOTION =
      rule("UiTransition", "轉場未使用標準動效", "請使用 AppMotion，或 100 到 200 毫秒的淡入淡出。");
  static final Issue SURFACE = rule("SurfaceEffect", "介面使用模糊或過重陰影", "請使用主題表面色與輕量陰影。");
  static final Issue BUTTON =
      rule("ButtonRadius", "按鈕圓角未使用共用尺寸", "請使用 AppTextButton、AppFilledButton 或 8 至 10 dp 的按鈕圓角。");

  private static final Set<String> GRADIENTS =
      Set.of(
          "linearGradient",
          "horizontalGradient",
          "verticalGradient",
          "radialGradient",
          "sweepGradient",
          "LinearGradient",
          "RadialGradient",
          "SweepGradient");

  private static final Set<String> UI_CALLS =
      Set.of("Color", "tween", "spring", "blur", "dropShadow", "innerShadow", "MochiButton");
  private static final Set<String> BUTTON_RADII =
      Set.of("Space.s100", "Space.s125", "8.dp", "9.dp", "10.dp");

  private static Issue rule(String id, String title, String message) {
    return Issue.create(id, title, message, Category.USABILITY, 6, Severity.ERROR, SOURCE);
  }

  @Override
  public Collection<String> getApplicableElements() {
    return List.of("gradient");
  }

  @Override
  public void visitElement(XmlContext context, Element element) {
    context.report(GRADIENT, element, context.getNameLocation(element), "請使用單色表面。");
  }

  @Override
  public List<Class<? extends UElement>> getApplicableUastTypes() {
    return List.of(UCallExpression.class);
  }

  @Override
  public UElementHandler createUastHandler(JavaContext context) {
    return new UElementHandler() {
      @Override
      public void visitCallExpression(UCallExpression call) {
        var identifier = call.getMethodIdentifier();
        if (identifier == null) return;
        String name = identifier.getName();
        boolean gradient = GRADIENTS.contains(name);
        if (!gradient && !UI_CALLS.contains(name)) return;
        var method = call.resolve();
        if (method == null || method.getContainingClass() == null) return;
        String owner = method.getContainingClass().getQualifiedName();
        if (owner == null
            || !(owner.startsWith("androidx.compose.")
                || owner.startsWith("ui.feice.mochi.")
                || owner.startsWith("android.graphics."))) return;
        if (gradient) {
          report(GRADIENT, call, "請使用單色表面。");
          return;
        }
        var args = call.getValueArguments();
        UExpression first = args.isEmpty() ? null : args.get(0);
        switch (name) {
          case "Color" -> {
            if (first instanceof ULiteralExpression literal
                && literal.getValue() instanceof Number
                && !context.getUastFile().getPackageName().equals("com.yuzlyn.mdeditor.ui.theme")) {
              report(COLOR, call, "請由主題取得顏色。");
            }
          }
          case "tween" -> {
            var duration = argument(call, method, "durationMillis");
            if (duration != null
                && duration.evaluate() instanceof Number ms
                && ms.intValue() != 0
                && (ms.intValue() < 100 || ms.intValue() > 200)) {
              report(MOTION, call, "請使用 100 到 200 毫秒的轉場或 snap()。");
            }
          }
          case "spring" -> {
            if (!context.getUastFile().getPackageName().equals("com.yuzlyn.mdeditor.ui.theme")) {
              report(MOTION, call, "請使用支援減少動態效果的 AppMotion。");
            }
          }
          case "blur", "dropShadow", "innerShadow" -> report(SURFACE, call, "請使用主題表面色。");
          case "MochiButton" -> {
            var radius = argument(call, method, "cornerRadius");
            if (radius == null || !BUTTON_RADII.contains(radius.asSourceString())) {
              report(BUTTON, call, "請使用共用按鈕或指定 Space.s100 到 Space.s125 的圓角。");
            }
          }
        }
      }

      private void report(Issue issue, UCallExpression call, String message) {
        context.report(issue, call, context.getNameLocation(call), message);
      }
    };
  }

  private static UExpression argument(
      UCallExpression call, com.intellij.psi.PsiMethod method, String name) {
    var parameters = method.getParameterList().getParameters();
    for (int i = 0; i < parameters.length; i++) {
      if (name.equals(parameters[i].getName())) return call.getArgumentForParameter(i);
    }
    return null;
  }
}
