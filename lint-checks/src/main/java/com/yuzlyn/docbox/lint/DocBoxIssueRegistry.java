package com.yuzlyn.docbox.lint;

import com.android.tools.lint.client.api.IssueRegistry;
import com.android.tools.lint.client.api.Vendor;
import com.android.tools.lint.detector.api.ApiKt;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

public final class DocBoxIssueRegistry extends IssueRegistry {
  @Override
  public Vendor getVendor() {
    return new Vendor(
        "DocBox", "com.yuzlyn.docbox", "https://github.com/yuzlyn/DocBox/issues", null);
  }

  @Override
  public int getApi() {
    return ApiKt.CURRENT_API;
  }

  @Override
  public List<Issue> getIssues() {
    return List.of(
        CursorWindowDetector.ISSUE,
        ReaderDetector.REORDER,
        ReaderDetector.SCROLL,
        ReaderDetector.OCCLUDER,
        ReaderDetector.GLOBAL,
        ReaderDetector.DIRECTION,
        ReaderDetector.LAYOUT,
        ReaderDetector.CONTROLS,
        TopBarScrollDetector.ISSUE,
        InteractionDetector.SHEET,
        InteractionDetector.ANCHOR,
        InteractionDetector.RANGE,
        InteractionDetector.GUIDE,
        InteractionDetector.TOUCH,
        InteractionMotionDetector.FEEDBACK,
        InteractionMotionDetector.PAGE,
        InteractionMotionDetector.REUSE,
        DesignDetector.GRADIENT,
        DesignDetector.COLOR,
        DesignDetector.MOTION,
        DesignDetector.SURFACE,
        DesignDetector.BUTTON);
  }
}
