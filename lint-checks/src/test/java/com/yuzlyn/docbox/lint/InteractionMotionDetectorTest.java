package com.yuzlyn.docbox.lint;

import com.android.tools.lint.checks.infrastructure.LintDetectorTest;
import com.android.tools.lint.checks.infrastructure.TestMode;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

public final class InteractionMotionDetectorTest extends LintDetectorTest {
  @Override
  protected Detector getDetector() {
    return new InteractionMotionDetector();
  }

  @Override
  protected List<Issue> getIssues() {
    return List.of(
        InteractionMotionDetector.FEEDBACK,
        InteractionMotionDetector.PAGE,
        InteractionMotionDetector.REUSE);
  }

  public void testFeedbackIsCheckedOnTheSameModifier() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
        package androidx.compose.foundation.test
        object Modifier
        fun Modifier.clickable(indication: Any? = this, onClick: () -> Unit) = this
        fun Modifier.combinedClickable(indication: Any?) = this
        fun Modifier.selectable(indication: Any?) = this
        fun Modifier.toggleable(indication: Any?) = this
        fun Modifier.triStateToggleable(indication: Any?) = this
        fun Modifier.pressRipple() = this
        fun Modifier.mochiPressDeform() = this
        fun Modifier.settingSurface() = this
        fun screen() {
            Modifier.clickable(indication = null) { Modifier.pressRipple() }
            Modifier.combinedClickable(null)
            Modifier.selectable(null)
            Modifier.toggleable(indication = null)
            Modifier.triStateToggleable(null)
            Modifier.clickable { }
            Modifier.pressRipple().clickable(null) { }
            Modifier.mochiPressDeform().combinedClickable(null)
            Modifier.toggleable(null).pressRipple()
            Modifier.selectable(null).settingSurface()
        }
        """))
        .run()
        .expectErrorCount(5);
  }

  public void testPageReplacedOutsideAnimatedBoundary() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
        package androidx.compose.runtime.test
        fun key(vararg keys: Any?, block: () -> Unit) = block()
        fun AnimatedContent(value: Any, block: () -> Unit) = block()
        fun HomeGrid() = Unit
        fun HorizontalPager() = Unit
        fun Appear() = Unit
        fun shelf(folder: String, mode: String, sortGeneration: Int) {
            key(folder, sortGeneration) { AnimatedContent(mode) { HomeGrid(); Appear() } }
            key(mode) { HorizontalPager() }
            key(sortGeneration) { HomeGrid(); Appear() }
            key(folder) { Appear() }
            AnimatedContent(folder) { HomeGrid() }
        }
        """))
        .run()
        .expectErrorCount(2);
  }

  public void testReuseMochiBridge() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
        package ui.feice.mochi.navigation
        fun MochiNavHost() = Unit
        fun rememberMochiNavigator() = Unit
        fun mochiNavSource() = Unit
        """),
            kotlin(
                """
        package com.yuzlyn.mdeditor.ui.component
        import ui.feice.mochi.navigation.*
        fun AppNavHost() = MochiNavHost()
        fun rememberAppNavigator() = rememberMochiNavigator()
        fun noteSource() = mochiNavSource()
        fun bypass() { MochiNavHost(); rememberMochiNavigator(); mochiNavSource() }
        """))
        .run()
        .expectErrorCount(3);
  }

  public void testLibraryFolderNeedsCardSource() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
        package com.yuzlyn.mdeditor.ui.library
        fun noteSource() = 1
        fun FolderCard(modifier: Int = 0) = Unit
        fun LibraryScreen() { FolderCard(); FolderCard(modifier = noteSource()) }
        """))
        .run()
        .expectErrorCount(1);
  }
}
