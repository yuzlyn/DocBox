package com.yuzlyn.docbox.lint;

import com.android.tools.lint.client.api.UElementHandler;
import com.android.tools.lint.detector.api.Category;
import com.android.tools.lint.detector.api.ConstantEvaluator;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Implementation;
import com.android.tools.lint.detector.api.Issue;
import com.android.tools.lint.detector.api.JavaContext;
import com.android.tools.lint.detector.api.Scope;
import com.android.tools.lint.detector.api.Severity;
import com.android.tools.lint.detector.api.SourceCodeScanner;
import java.util.List;
import java.util.regex.Pattern;
import org.jetbrains.uast.UAnnotation;
import org.jetbrains.uast.UElement;

/** Room 的查詢常用 Kotlin 常數拼接，先求值再檢查投影。 */
public final class CursorWindowDetector extends Detector implements SourceCodeScanner {
    static final Issue ISSUE = Issue.create("UnboundedNoteContent", "查詢整篇筆記可能使 App 無法啟動",
            "SQLite 的 CursorWindow 裝不下一整列時會丟出 SQLiteBlobTooBigException。"
            + "筆記和草稿的正文須限制單列大小，超過上限時在同一交易內分段讀回。LIMIT 1 無法限制單列大小。",
            Category.CORRECTNESS, 10, Severity.ERROR,
            new Implementation(CursorWindowDetector.class, Scope.JAVA_FILE_SCOPE));

    private static final Pattern QUERY = Pattern.compile(
            "(?is)\\bselect\\s+(?:distinct\\s+)?(.*?)\\s+from\\s+(?:\\w+\\.)?mdeditor_note(?:s|_drafts)\\b");
    private static final Pattern COLUMN = Pattern.compile(
            "(?i)(?:^|,)\\s*(?:\\w+\\s*\\.\\s*)?(?:\\*|content)(?:\\s+(?:as\\s+)?\\w+)?\\s*(?:,|$)");

    @Override public List<Class<? extends UElement>> getApplicableUastTypes() {
        return List.of(UAnnotation.class);
    }

    @Override public UElementHandler createUastHandler(JavaContext context) {
        return new UElementHandler() {
            @Override public void visitAnnotation(UAnnotation annotation) {
                if (!"androidx.room.Query".equals(annotation.getQualifiedName())) return;
                var value = annotation.findAttributeValue("value");
                if (value == null || !(ConstantEvaluator.evaluate(context, value) instanceof String sql)) return;
                var query = QUERY.matcher(sql.replaceAll("[`\\\"\\[\\]]", ""));
                while (query.find()) {
                    if (COLUMN.matcher(query.group(1)).find()) {
                        context.report(ISSUE, annotation, context.getLocation(value),
                                "請限制筆記或草稿正文的單列大小，並用 readChunks 讀取大檔。");
                        return;
                    }
                }
            }
        };
    }
}
