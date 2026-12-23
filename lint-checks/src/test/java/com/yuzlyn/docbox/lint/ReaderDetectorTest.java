package com.yuzlyn.docbox.lint;

import com.android.tools.lint.checks.infrastructure.LintDetectorTest;
import com.android.tools.lint.checks.infrastructure.TestMode;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

public final class ReaderDetectorTest extends LintDetectorTest {
  @Override
  protected Detector getDetector() {
    return new ReaderDetector();
  }

  @Override
  protected List<Issue> getIssues() {
    return List.of(ReaderDetector.CONTROLS, ReaderDetector.GLOBAL);
  }

  public void testShareLayoutControlsButKeepVolumeChangesLocal() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
        package com.yuzlyn.mdeditor.ui.i18n
        class AppStrings(val readerMargin: String, val readerModePaged: String, val title: String)
        fun AppChip(label: String) = Unit
        fun MochiListRow(title: String) = Unit
        fun updateAppSettings() = Unit
        fun ReaderLayoutControls(s: AppStrings, change: () -> Unit) {
            AppChip(s.readerModePaged)
            MochiListRow(title = s.readerMargin)
        }
        fun ReaderDefaultsScreen(s: AppStrings) {
            ReaderLayoutControls(s) { updateAppSettings() }
            AppChip(label = s.readerModePaged)
            MochiListRow(s.title)
        }
        fun PdfReader(s: AppStrings) {
            MochiListRow(title = s.readerMargin)
            updateAppSettings()
        }
        """))
        .run()
        .expectErrorCount(3);
  }
}
