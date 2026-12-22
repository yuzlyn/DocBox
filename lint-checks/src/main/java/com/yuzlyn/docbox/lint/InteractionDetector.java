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
import java.util.List;
import org.jetbrains.uast.UCallExpression;
import org.jetbrains.uast.UElement;
import org.jetbrains.uast.UIfExpression;
import org.jetbrains.uast.UMethod;
import org.jetbrains.uast.UVariable;
import org.jetbrains.uast.visitor.AbstractUastVisitor;

/** Keep sheet insets, selection geometry and the editor's text layout under one owner each. */
public final class InteractionDetector extends Detector implements SourceCodeScanner {
  private static final Implementation SOURCE =
      new Implementation(InteractionDetector.class, Scope.JAVA_FILE_SCOPE);
  static final Issue SHEET =
      Issue.create(
          "UnsharedAppSheet",
          "底部面板重複管理視窗邊距",
          "統一由 AppSheet 呼叫 MochiSheet，鍵盤的避讓只交給 Mochi 處理一次。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue ANCHOR =
      Issue.create(
          "ReaderSelectionAnchor",
          "選詞選單未使用視窗座標",
          "選區已換成實體像素。請加上 WebView 的視窗原點，交給 MochiEditMenu 定位。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue RANGE =
      Issue.create(
          "ReaderSelectionGeometry",
          "長按命中與高亮未共用文字範圍",
          "插入點可能落在字的前面或後面。請用 Range 的實際字框驗證兩側，再以同一個範圍畫高亮和回傳文字。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue GUIDE =
      Issue.create(
          "WritingGuideLayoutReset",
          "切換分隔線時清除了排版",
          "無與分隔線共用 BasicTextField 排版。只切換底線時 onTextLayout 可能不再觸發。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);

  static final Issue TOUCH =
      Issue.create(
          "EditorBodyTouchBlocked",
          "滿版留白層攔截橫排正文點擊",
          "橫排的留白點擊應掛在正文容器。獨立的滿版點擊層可能只觸發聚焦，讓文字欄位與作文格無法定位游標。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);

  private static void checkPaperTap(JavaContext context, UCallExpression box) {
    // 僅檢查獨立的空 Box，略過有內容的父容器和直排專用的留白層。
    var arguments = box.getValueArguments();
    if (arguments.size() != 1) return;
    UElement child = box;
    for (UElement p = box.getUastParent(); p != null; child = p, p = p.getUastParent()) {
      if (p instanceof UIfExpression branch
          && java.util.Objects.equals(child, branch.getThenExpression())
          && "verticalLayout".equals(branch.getCondition().asSourceString())) return;
      if (p instanceof UMethod method) {
        if (!"EditorScreen".equals(method.getName())) return;
        break;
      }
    }
    class ModifierCheck extends AbstractUastVisitor {
      boolean fullSize, clickable;

      @Override
      public boolean visitCallExpression(UCallExpression call) {
        String name = call.getMethodName();
        if ("matchParentSize".equals(name) || "fillMaxSize".equals(name)) fullSize = true;
        if ("clickable".equals(name)
            || ("then".equals(name)
                && call.getValueArguments().stream()
                    .anyMatch(arg -> "paperTap".equals(arg.asSourceString())))) clickable = true;
        return true;
      }
    }
    ModifierCheck check = new ModifierCheck();
    arguments.get(0).accept(check);
    if (check.fullSize && check.clickable)
      context.report(TOUCH, box, context.getNameLocation(box), "請將留白點擊掛在橫排正文 Column，獨立留白層只保留在直排分支");
  }

  private static void checkCall(JavaContext context, UCallExpression call) {
    // Kotlin value-class parameters can mangle the resolved JVM name of MochiSheet.
    var identifier = call.getMethodIdentifier();
    if (identifier == null) return;
    String name = identifier.getName();
    if (name.equals("Box") && context.file.getName().equals("EditorScreen.kt")) {
      checkPaperTap(context, call);
      return;
    }
    if (!name.equals("MochiSheet") && !name.equals("imePadding") && !name.equals("remember"))
      return;
    if (name.equals("remember")) {
      if (!context.file.getName().equals("EditorScreen.kt")) return;
      if (call.getValueArguments().stream()
          .noneMatch(arg -> "writingGuide".equals(arg.asSourceString()))) return;
      for (UElement p = call.getUastParent();
          p != null && !(p instanceof UMethod);
          p = p.getUastParent()) {
        if (p instanceof UVariable variable && "bodyLayout".equals(variable.getName())) {
          context.report(
              GUIDE, call, context.getNameLocation(call), "正文排版只需區分 gridActive，請移除 writingGuide 鍵");
          break;
        }
      }
      return;
    }
    boolean shared = false;
    for (UElement p = call.getUastParent(); p != null; p = p.getUastParent()) {
      if (p instanceof UMethod m
          && "AppSheet".equals(m.getName())
          && context.getEvaluator().isMemberInClass(m, "com.yuzlyn.mdeditor.ui.theme.AppDialogsKt"))
        shared = true;
      if (name.equals("imePadding")
          && p instanceof UCallExpression parent
          && "AppSheet".equals(parent.getMethodName())) shared = true;
    }
    if (name.equals("MochiSheet") && !shared) {
      context.report(SHEET, call, context.getNameLocation(call), "請經由 AppSheet 開啟底部面板");
    } else if (name.equals("imePadding") && shared) {
      context.report(SHEET, call, context.getNameLocation(call), "面板已有鍵盤避讓，移除額外的 imePadding");
    }
  }

  @Override
  public List<Class<? extends UElement>> getApplicableUastTypes() {
    return List.of(UMethod.class, UCallExpression.class);
  }

  @Override
  public UElementHandler createUastHandler(JavaContext context) {
    return new UElementHandler() {
      @Override
      public void visitCallExpression(UCallExpression call) {
        checkCall(context, call);
      }

      @Override
      public void visitMethod(UMethod method) {
        if (method.getName().equals("ReaderSelectionMenu")
            && context.file.getName().equals("ReaderSelectionMenu.kt")) {
          class AnchorCheck extends AbstractUastVisitor {
            boolean anchored;

            @Override
            public boolean visitCallExpression(UCallExpression call) {
              if ("MochiEditMenu".equals(call.getMethodName())) {
                anchored =
                    call.getValueArguments().stream()
                        .anyMatch(
                            arg ->
                                arg.asSourceString()
                                    .replaceAll("\\s+", "")
                                    .contains("selection.bounds.translate(origin)"));
              }
              return anchored;
            }
          }
          AnchorCheck check = new AnchorCheck();
          method.accept(check);
          if (!check.anchored)
            context.report(
                ANCHOR,
                method,
                context.getNameLocation(method),
                "請將 selection.bounds.translate(origin) 傳給 MochiEditMenu");
        }
        if (!method.getName().equals("script")
            || method.getSourcePsi() == null
            || !context
                .getEvaluator()
                .isMemberInClass(method, "com.yuzlyn.mdeditor.data.book.ChapterHtml")) return;
        // The WebView program is embedded JavaScript in a Kotlin raw string, outside Kotlin UAST.
        String js =
            method.getSourcePsi().getText().replaceAll("(?s)/\\*.*?\\*/|//[^\\n]*|\\s+", "");
        if (!js.contains("check(node,offset)")
            || !js.contains("check(node,offset-1)")
            || !js.contains("probe.getClientRects()")
            || !js.contains("hit=characterAtPoint(x,y)")
            || !js.contains("rects=selectionRects(range)")
            || !js.contains("newHighlight(range)")
            || !js.contains("SEL.text=String(range)")) {
          context.report(
              RANGE, method, context.getNameLocation(method), "請比對插入點前後的實際字框，讓文字、高亮與端點共用選區 Range");
        }
      }
    };
  }
}
