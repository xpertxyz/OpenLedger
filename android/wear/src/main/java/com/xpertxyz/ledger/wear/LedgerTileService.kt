package com.xpertxyz.ledger.wear

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.ResolvableFuture
import com.google.common.util.concurrent.ListenableFuture
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The tile: the card one swipe right of the watch face.
 *
 * This is the whole reason the app is worth building. Opening an app on a watch means raising
 * the wrist, finding the launcher, scrolling and tapping — by which time the card machine has
 * timed out. A tile is one swipe, and the Add button on it goes straight to the amount screen.
 *
 * Drawn with ProtoLayout rather than Compose because a tile is rendered by the system launcher
 * in a different process: what is handed over is a serialised layout tree, not a running
 * composition. Nothing here can react to anything — it paints [Store]'s cached summary, and
 * [refresh] is what asks the system to come and collect a new one.
 */
class LedgerTileService : TileService() {

    /**
     * Whatever palette the account last sent. A tile is rendered in the launcher's process from
     * a serialised layout tree, so there is no composition here to read it from — and it is a
     * `get()` rather than a stored value because the service outlives a palette change.
     */
    private val pal: Palette get() = Palette.of(this)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        // Never fetches. A tile request runs on the launcher's schedule with a hard deadline,
        // and a Bluetooth-proxied HTTP call would blow through it and render nothing. The app
        // and the sync worker keep the cache warm; this only ever draws it.
        val s = Store.summary(this)
        val currency = s?.optString("currency", "₹") ?: "₹"
        val indian = (s?.optString("numfmt", "indian") ?: "indian") == "indian"

        // ready(), not "has a token": Phone mode never has one, and the tile told every watch
        // reading the phone's ledger to "connect" instead of showing it.
        val root = if (!Store.ready(this)) {
            column(
                text("Open Ledger", 16, pal.accent.toArgb(), bold = true),
                text("Tap to connect", 12, pal.muted.toArgb()),
            )
        } else {
            // Yesterday's cache holds yesterday's total; "—" until the app or the sync worker
            // fetches today's. The freshness interval below is what redraws this at midnight.
            val today = if (s != null && Store.fetchedToday(this)) money(s.optDouble("today", 0.0), currency, indian) else "—"
            column(
                text("Today", 12, pal.muted.toArgb()),
                text(today, 30, pal.text.toArgb(), bold = true),
                text(
                    (s?.optString("month_label") ?: "This month") + "  " +
                        money(s?.optDouble("month", 0.0) ?: 0.0, currency, indian),
                    12,
                    pal.muted.toArgb(),
                ),
                spacer(8),
                addButton(),
            )
        }

        // The whole tile is tappable and opens the app; the Add button inside it skips the
        // home screen entirely. Two targets, because "check the total" and "log a spend" are
        // both one gesture from the watch face and neither should cost the other a tap.
        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId("open")
            .setOnClick(launch(MainActivity::class.java.name))
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES)
            // Numbers are pushed by refresh() whenever they change, so this is not a poll — it
            // fires once, just after midnight, when "Today" stops being true of the cached
            // figure. Redrawing then costs nothing: it reads the cache and fetches nothing.
            .setFreshnessIntervalMillis(
                Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay()).toMillis() + 1_000
            )
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(
                                        LayoutElementBuilders.Box.Builder()
                                            .setWidth(expand())
                                            .setHeight(expand())
                                            .setModifiers(
                                                ModifiersBuilders.Modifiers.Builder()
                                                    .setClickable(clickable)
                                                    .build()
                                            )
                                            .addContent(root)
                                            .build()
                                    )
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
        return done(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> =
        // No images: every pixel of this tile is text and colour, which is also why it costs
        // nothing to redraw after every expense.
        done(ResourceBuilders.Resources.Builder().setVersion(RESOURCES).build())

    /**
     * A ListenableFuture that is already finished.
     *
     * androidx's ResolvableFuture rather than Guava's Futures.immediateFuture: the tiles
     * library only puts the ListenableFuture *interface* on the classpath, and pulling all of
     * Guava onto a watch to call one static factory is not a trade worth making.
     */
    private fun <T> done(value: T): ListenableFuture<T> =
        ResolvableFuture.create<T>().apply { set(value) }

    // ── layout helpers ───────────────────────────────────────────────────

    private fun column(vararg children: LayoutElementBuilders.LayoutElement) =
        LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .apply { children.forEach { addContent(it) } }
            .build()

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) =
        LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(androidx.wear.protolayout.DimensionBuilders.sp(size.toFloat()))
                    .setColor(argb(color))
                    .setWeight(
                        LayoutElementBuilders.FontWeightProp.Builder()
                            .setValue(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                            .build()
                    )
                    .build()
            )
            .setMaxLines(1)
            .build()

    private fun spacer(height: Int) =
        LayoutElementBuilders.Spacer.Builder().setHeight(dp(height.toFloat())).build()

    private fun addButton(): LayoutElementBuilders.LayoutElement =
        LayoutElementBuilders.Box.Builder()
            .setWidth(dp(112f))
            .setHeight(dp(40f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(pal.accent.toArgb()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(20f)).build())
                            .build()
                    )
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId("add")
                            .setOnClick(launch(AddActivity::class.java.name))
                            .build()
                    )
                    .build()
            )
            .addContent(text("+ Add", 15, pal.surface.toArgb(), bold = true))
            .build()

    private fun launch(activity: String) =
        ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(activity)
                    .build()
            )
            .build()

    companion object {
        private const val RESOURCES = "1"

        /**
         * Tell the system this tile's numbers moved. Cheap and safe to call after every write —
         * if the tile is not on the watch face, or the service is not bound, this is a no-op.
         */
        fun refresh(ctx: Context) {
            runCatching { getUpdater(ctx).requestUpdate(LedgerTileService::class.java) }
        }
    }
}
