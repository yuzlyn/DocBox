package com.yuzlyn.mdeditor.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.effect.overscroll.rememberMochiOverscrollEffect
import ui.feice.mochi.effect.scroll.MochiScrollTransitions
import ui.feice.mochi.effect.scroll.mochiScrollTransition

private val homeEdge = MochiScrollTransitions.edgeFade()

internal fun Modifier.homeScrollTransition() = mochiScrollTransition(transition = homeEdge)

@Composable
internal fun HomeGrid(
    columns: StaggeredGridCells,
    state: LazyStaggeredGridState,
    contentPadding: PaddingValues,
    content: LazyStaggeredGridScope.() -> Unit,
) {
    val effect = rememberMochiOverscrollEffect()
    val reduced = mochiReduceMotion()
    val shortGridScroll =
        remember(state, effect) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (
                        state.canScrollForward ||
                            state.canScrollBackward ||
                            available.y == 0f ||
                            source != NestedScrollSource.UserInput
                    )
                        return Offset.Zero
                    return effect.applyToScroll(Offset(0f, available.y), source) { Offset.Zero }
                }

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity {
                    if (state.canScrollForward || state.canScrollBackward || effect.offset.y == 0f)
                        return Velocity.Zero
                    val vertical = Velocity(0f, available.y)
                    effect.applyToFling(vertical) { Velocity.Zero }
                    return vertical
                }
            }
        }
    LazyVerticalStaggeredGrid(
        columns = columns,
        state = state,
        modifier =
            Modifier.fillMaxSize()
                .clipToBounds()
                .then(if (reduced) Modifier else Modifier.nestedScroll(shortGridScroll)),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(Space.s100),
        verticalItemSpacing = Space.s100,
        flingBehavior = MochiScrollDefaults.flingBehavior(),
        overscrollEffect = if (reduced) null else effect,
        content = content,
    )
}
