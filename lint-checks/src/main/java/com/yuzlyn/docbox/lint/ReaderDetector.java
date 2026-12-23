package com.yuzlyn.docbox.lint;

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
import org.jetbrains.uast.UMethod;
import org.jetbrains.uast.UQualifiedReferenceExpression;
import org.jetbrains.uast.USimpleNameReferenceExpression;
import org.jetbrains.uast.visitor.AbstractUastVisitor;

/** Checks the actual Kotlin calls, including callbacks nested in Compose content lambdas. */
public final class ReaderDetector extends Detector implements SourceCodeScanner {
  private static final Implementation SOURCE =
      new Implementation(ReaderDetector.class, Scope.JAVA_FILE_SCOPE);
  static final Issue REORDER =
      Issue.create(
          "BookSourceReordered",
          "開書時重排來源卡片",
          "記錄開啟時間後立即刷新最近書目會把來源移出畫面。保留書架順序，等使用者排序或重新進入書庫再刷新。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue SCROLL =
      Issue.create(
          "LibraryScrollStateLost",
          "書庫重建時遺失捲動位置",
          "從閱讀器再開設定會卸載書庫頁。將兩種網格的狀態與書目一起保存在導航宿主外。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue OCCLUDER =
      Issue.create(
          "HomeBarMissingNavOccluder",
          "返回中的卡片可能遮住頂欄",
          "返回時 Mochi 會讓來源卡片跟著清單捲動。請在自訂頂欄最外層的 AppSurface 套用 mochiNavOccluder()，讓導航宿主將整條頂欄畫在卡片上方。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue GLOBAL =
      Issue.create(
          "GlobalReaderOverride",
          "閱讀器改寫全域偏好",
          "書內的個人化操作應更新本書目前排版的 DataStore 偏好。全域設定頁才改預設值。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);
  static final Issue DIRECTION =
      Issue.create(
          "ReaderDirectionReset",
          "切換直橫排時重設翻頁方式",
          "切換方向只切換當前書的設定組，翻頁方式由該方向的已存值決定。",
          Category.CORRECTNESS,
          8,
          Severity.ERROR,
          SOURCE);

  static final Issue CONTROLS =
      Issue.create(
          "ReuseReaderLayoutControls",
          "重複建立閱讀排版控制項",
          "設定頁、PDF 和電子書共用 ReaderLayoutControls，讓翻頁、方向及留白範圍保持一致。",
          Category.CORRECTNESS,
          7,
          Severity.ERROR,
          SOURCE);
  static final Issue LAYOUT =
      Issue.create(
          "SharedLibraryLayout",
          "書庫與筆記共用排版偏好",
          "書庫讀取 libraryLayout，筆記讀取 noteLayout，兩個開關可分別切換瀑布流和列表。",
          Category.CORRECTNESS,
          7,
          Severity.ERROR,
          SOURCE);

  @Override
  public List<String> getApplicableMethodNames() {
    return List.of(
        "MochiListRow",
        "toggleRow",
        "AppChip",
        "AppSurface",
        "LibraryScreen",
        "rememberLazyStaggeredGridState",
        "reload",
        "updateAppSettings",
        "copy");
  }

  @Override
  public void visitMethodCall(JavaContext context, UCallExpression call, PsiMethod method) {
    String name = method.getName();
    if (name.equals("AppChip") || name.equals("MochiListRow") || name.equals("toggleRow")) {
      if (inside(call, "ReaderLayoutControls")) return;
      var label = argument(call, method, name.equals("AppChip") ? "label" : "title");
      if (label instanceof UQualifiedReferenceExpression ref
          && ref.getReceiver().getExpressionType() != null
          && ref.getReceiver()
              .getExpressionType()
              .equalsToText("com.yuzlyn.mdeditor.ui.i18n.AppStrings")
          && ref.getSelector() instanceof USimpleNameReferenceExpression prop) {
        switch (prop.getIdentifier()) {
          case "readerModePaged",
              "readerModeScrollVertical",
              "readerModeScrollHorizontal",
              "readerMargin",
              "readerLineHeight",
              "readerCornerQuotes",
              "pdfRightToLeft" ->
              report(context, call, CONTROLS, "請重用 ReaderLayoutControls 或 ReaderLayoutSheet。");
        }
      }
    } else if (name.equals("AppSurface")) {
      // The search capsule is another AppSurface inside the bar. Only the outer surface counts.
      if ((inside(call, "HomeTopBar")
              || inside(call, "FolderTopBar")
              || inside(call, "SelectionTopBar"))
          && !inside(call, "AppSurface")
          && !hasNavOccluder(argument(call, method, "modifier"))) {
        report(context, call, OCCLUDER, "在頂欄最外層的 modifier 加上 .mochiNavOccluder()");
      }
    } else if (name.equals("LibraryScreen")) {
      UExpression layout = argument(call, method, "layout");
      if (layout instanceof UQualifiedReferenceExpression ref) layout = ref.getSelector();
      if (layout instanceof USimpleNameReferenceExpression prop
          && prop.getIdentifier().equals("noteLayout")) {
        report(context, call, LAYOUT, "書庫請使用 libraryLayout");
      }
    } else if (name.equals("rememberLazyStaggeredGridState") && inside(call, "LibraryScreen")) {
      report(context, call, SCROLL, "請使用 rememberLibraryShelf 持有的 masonryState 或 listState");
    } else if (name.equals("reload")
        && ((inside(call, "recordOpened")
                && context
                    .getEvaluator()
                    .isMemberInClass(method, "com.yuzlyn.mdeditor.ui.library.LibraryShelf"))
            || (inside(call, "BookCard") && inside(call, "LibraryScreen")))) {
      report(context, call, REORDER, "保留來源卡片，開書時只呼叫 library.touch(book)");
    } else if (name.equals("updateAppSettings") && inReader(call)) {
      report(context, call, GLOBAL, "請改用本書的閱讀偏好");
    } else if (name.equals("copy") && inReader(call)) {
      boolean global =
          context
              .getEvaluator()
              .isMemberInClass(method, "com.yuzlyn.mdeditor.data.settings.AppSettings");
      if (global) report(context, call, GLOBAL, "請對本書的設定做增量修改");
      if ((global
              || context
                  .getEvaluator()
                  .isMemberInClass(method, "com.yuzlyn.mdeditor.data.settings.ReaderSettings"))
          && call.getValueArguments().size() > 1
          && argument(call, method, global ? "readerVertical" : "vertical") != null) {
        report(context, call, DIRECTION, "切換方向時請只更新方向，讓目標排版還原自己的設定");
      }
    }
  }

  private static boolean inReader(UCallExpression call) {
    // 共用控制項的回呼可由設定頁傳入，依回呼的宣告位置判斷作用域。
    for (UElement p = call.getUastParent(); p != null; p = p.getUastParent()) {
      if (p instanceof UMethod method) {
        return switch (method.getName()) {
          case "ReaderScreen", "PdfViewerScreen", "PdfReader", "ReaderLayoutControls" -> true;
          default -> false;
        };
      }
    }
    return false;
  }

  private static boolean hasNavOccluder(UExpression modifier) {
    if (modifier == null) return false;
    class Check extends AbstractUastVisitor {
      boolean found;

      @Override
      public boolean visitCallExpression(UCallExpression call) {
        if ("mochiNavOccluder".equals(call.getMethodName())) {
          PsiMethod method = call.resolve();
          found =
              method != null
                  && method.getContainingClass() != null
                  && "ui.feice.mochi.navigation.MochiNavModifiersKt"
                      .equals(method.getContainingClass().getQualifiedName());
        }
        return found;
      }
    }
    Check check = new Check();
    modifier.accept(check);
    return check.found;
  }

  private static boolean inside(UElement element, String name) {
    for (UElement p = element.getUastParent(); p != null; p = p.getUastParent()) {
      if (p instanceof UCallExpression call && name.equals(call.getMethodName())) return true;
      if (p instanceof UMethod method && name.equals(method.getName())) return true;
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

  private static void report(
      JavaContext context, UCallExpression call, Issue issue, String message) {
    context.report(issue, call, context.getNameLocation(call), message);
  }
}
