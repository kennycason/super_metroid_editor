package com.supermetroid.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.supermetroid.editor.rom.MinimapData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import kotlin.math.ceil
import kotlin.math.floor

internal const val WORLD_DETAIL_START = 128f
private const val CHUNK_SCREENS = 2
private const val CHUNK_EDGE = NATIVE_MAP_SCREEN * CHUNK_SCREENS
private const val DETAIL_CACHE_CHUNKS = (128 * 1024 * 1024) / (CHUNK_EDGE * CHUNK_EDGE * 4)
private const val DETAIL_BATCH_CHUNKS = 8

/** A chunk uses the local coordinates of an area and can be reused when that area moves. */
internal data class WorldDetailChunk(val area: Int, val x: Int, val y: Int) {
    fun screens() = Rectangle(x, y, CHUNK_SCREENS, CHUNK_SCREENS)
}

internal data class WorldDetailPlan(
    val visible: List<WorldDetailChunk> = emptyList(),
    val requested: List<WorldDetailChunk> = emptyList(),
)

internal fun planWorldDetail(
    view: WorldViewport,
    placements: List<WorldMapPlacement>,
    limit: Int = DETAIL_CACHE_CHUNKS,
    translation: (WorldMapPlacement) -> Offset = { Offset.Zero },
): WorldDetailPlan {
    if (view.cell < WORLD_DETAIL_START || view.size.width == 0 || view.size.height == 0) return WorldDetailPlan()

    data class Candidate(val chunk: WorldDetailChunk, val visible: Boolean, val distanceSquared: Float)

    val start = view.screen(Offset.Zero)
    val end = view.screen(Offset(view.size.width.toFloat(), view.size.height.toFloat()))
    val center = (start + end) / 2f
    val candidates = buildList {
        for (piece in placements) {
            val motion = translation(piece)
            val offset = Offset(piece.offset.x.toFloat(), piece.offset.y.toFloat()) + motion
            val left = start.x - offset.x
            val top = start.y - offset.y
            val right = end.x - offset.x
            val bottom = end.y - offset.y
            val firstX = floor(maxOf(0f, left - CHUNK_SCREENS) / CHUNK_SCREENS).toInt()
            val firstY = floor(maxOf(0f, top - CHUNK_SCREENS) / CHUNK_SCREENS).toInt()
            val endX = ceil(minOf(MinimapData.MAP_WIDTH.toFloat(), right + CHUNK_SCREENS) / CHUNK_SCREENS).toInt()
            val endY = ceil(minOf(MinimapData.MAP_HEIGHT.toFloat(), bottom + CHUNK_SCREENS) / CHUNK_SCREENS).toInt()
            for (chunkY in firstY until endY) for (chunkX in firstX until endX) {
                val chunk = WorldDetailChunk(piece.area, chunkX * CHUNK_SCREENS, chunkY * CHUNK_SCREENS)
                val region = chunk.screens()
                if (piece.regions.none(region::intersects)) continue
                val visible = chunk.x < right && chunk.x + CHUNK_SCREENS > left &&
                    chunk.y < bottom && chunk.y + CHUNK_SCREENS > top
                val dx = chunk.x + offset.x + CHUNK_SCREENS / 2f - center.x
                val dy = chunk.y + offset.y + CHUNK_SCREENS / 2f - center.y
                add(Candidate(chunk, visible, dx * dx + dy * dy))
            }
        }
    }.sortedWith(compareByDescending<Candidate> { it.visible }.thenBy { it.distanceSquared })
        .distinctBy { it.chunk }.take(limit)
    return WorldDetailPlan(
        candidates.filter { it.visible }.map { it.chunk },
        candidates.map { it.chunk },
    )
}

internal data class WorldDetailTile(val chunk: WorldDetailChunk, val image: ImageBitmap)

/** All chunks have the same pixel cost. Access order keeps panning back to recent areas fast. */
internal class WorldDetailCache(private val capacity: Int = DETAIL_CACHE_CHUNKS) {
    private val tiles = linkedMapOf<WorldDetailChunk, WorldDetailTile>()
    private var revision by mutableIntStateOf(0)

    fun ready(chunks: List<WorldDetailChunk>): List<WorldDetailTile> {
        revision
        return chunks.mapNotNull(tiles::get)
    }

    fun missing(chunks: List<WorldDetailChunk>): List<WorldDetailChunk> {
        // Touch nearer chunks last so they survive longer if the view changes again.
        for (chunk in chunks.asReversed()) tiles.remove(chunk)?.let { tiles[chunk] = it }
        return chunks.filterNot(tiles::containsKey)
    }

    fun store(batch: List<WorldDetailTile>) {
        for (tile in batch) {
            tiles.remove(tile.chunk)
            if (tiles.size == capacity) tiles.remove(tiles.keys.first())
            tiles[tile.chunk] = tile
        }
        revision++
    }
}

internal data class WorldDetailView(
    val tiles: List<WorldDetailTile>,
    val loading: Boolean,
    val error: String?,
)

@Composable
internal fun worldDetailView(artwork: RoomArtwork?, plan: WorldDetailPlan): WorldDetailView {
    val cache = remember(artwork) { WorldDetailCache() }
    val currentPlan by rememberUpdatedState(plan)
    var error by remember(artwork) { mutableStateOf<String?>(null) }
    LaunchedEffect(artwork, cache) {
        if (artwork == null) return@LaunchedEffect
        // Changes to priority within the same set should let the current batch finish.
        snapshotFlow { currentPlan.requested.toSet() }.collectLatest {
            error = null
            try {
                for (batch in cache.missing(currentPlan.requested).chunked(DETAIL_BATCH_CHUNKS)) {
                    val rendered = withContext(Dispatchers.Default) {
                        batch.groupBy { it.area }.flatMap { (area, chunks) ->
                            ensureActive()
                            val images = artwork.nativeRegions(area, chunks.map(WorldDetailChunk::screens))
                            chunks.zip(images) { chunk, image ->
                                ensureActive()
                                WorldDetailTile(chunk, image.toComposeImageBitmap())
                            }
                        }
                    }
                    cache.store(rendered)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                error = problem.message ?: "Could not render native room artwork."
            }
        }
    }
    val ready = cache.ready(plan.visible)
    return WorldDetailView(ready, artwork != null && error == null && ready.size < plan.visible.size, error)
}
