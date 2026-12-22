package com.yuzlyn.docbox.lint;

import com.android.tools.lint.checks.infrastructure.LintDetectorTest;
import com.android.tools.lint.checks.infrastructure.TestMode;
import com.android.tools.lint.detector.api.Detector;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

public final class DesignDetectorTest extends LintDetectorTest {
  @Override
  protected Detector getDetector() {
    return new DesignDetector();
  }

  @Override
  protected List<Issue> getIssues() {
    return List.of(
        DesignDetector.GRADIENT,
        DesignDetector.COLOR,
        DesignDetector.MOTION,
        DesignDetector.SURFACE,
        DesignDetector.BUTTON);
  }

  public void testCompose() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
                package androidx.compose.testing
                fun Color(value: Long) = value
                fun tween(durationMillis: Int) = durationMillis
                fun linearGradient() = Unit
                fun blur() = Unit
                fun MochiButton(cornerRadius: Int = 32) = Unit
                val Int.dp get() = this
                fun screen() {
                    Color(0xFF123456)
                    tween(durationMillis = 250)
                    linearGradient()
                    blur()
                    MochiButton()
                    MochiButton(cornerRadius = 20.dp)
                    tween(150)
                    MochiButton(cornerRadius = 10.dp)
                }
                """))
        .run()
        .expectErrorCount(6);
  }

  public void testUnrelatedMethods() {
    lint()
        .allowMissingSdk()
        .testModes(TestMode.DEFAULT)
        .files(
            kotlin(
                """
                package sample.image
                fun blur() = Unit
                fun Color(value: Long) = value
                fun draw() {
                    blur()
                    Color(0xFF123456)
                }
                """))
        .run()
        .expectClean();
  }

  public void testResource() {
    lint()
        .allowMissingSdk()
        .files(
            xml(
                "res/drawable/card.xml",
                """
                <shape xmlns:android="http://schemas.android.com/apk/res/android">
                    <gradient android:startColor="#ffffff" android:endColor="#000000" />
                </shape>
                """))
        .run()
        .expectErrorCount(1);
  }
}
