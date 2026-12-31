// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import androidx.compose.ui.platform.testTag
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Bounds come from the owner-supplied manifest and share its 941 × 1672 canvas.
private data class CassetteRect(val x: Int, val y: Int, val width: Int, val height: Int)
private data class CassetteSprite(@param:DrawableRes val image: Int, val bounds: CassetteRect)

private val tapeBed = CassetteSprite(R.drawable.mio_cassette_tape_window_background, CassetteRect(82, 484, 779, 253))
private val leftReel = CassetteSprite(R.drawable.mio_cassette_reel_left, CassetteRect(140, 493, 234, 234))
private val rightReel = CassetteSprite(R.drawable.mio_cassette_reel_right, CassetteRect(559, 493, 234, 234))
// Optical centers measured at the spindle of each supplied 222 px sprite.
private val leftPivot = IntOffset(128, 114)
private val rightPivot = IntOffset(106, 114)
private fun CassetteRect.axis(pivot: IntOffset) =
    Offset(x + width * pivot.x / 222f, y + height * pivot.y / 222f)
private val leftAxis = leftReel.bounds.axis(leftPivot)
private val rightAxis = rightReel.bounds.axis(rightPivot)
private val label = CassetteSprite(R.drawable.mio_cassette_label_blank, CassetteRect(75, 371, 781, 111))
private val frame = CassetteSprite(R.drawable.mio_cassette_window_frame, CassetteRect(52, 323, 843, 553))

private fun CassetteRect.place(unit: Dp, originY: Int = 0) = Modifier.offset(unit * x, unit * (y - originY)).size(unit * width, unit * height)

@Composable
private fun Sprite(sprite: CassetteSprite, modifier: Modifier) {
    Image(painterResource(sprite.image), contentDescription = null, modifier = modifier, contentScale = ContentScale.FillBounds)
}

/** Cassette artwork keeps its original layers and motion; the shell uses the shared player. */
@Composable
internal fun MioCassetteSprites(
    state: CassetteScreenState, actions: CassetteActions, packs: State<TapePacks>,
    tapeSeek: Modifier, visible: Boolean = true,
    appColors: ColorScheme = MaterialTheme.colorScheme,
    lyricContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val known = state.timelineKnown && state.durationMs > 0
    MaterialTheme(colorScheme = appColors) {
        CompositionLocalProvider(LocalContentColor provides appColors.onBackground) {
            Column(Modifier.fillMaxSize().mioGraphite().testTag("mio-studio-player")) {
                MioNowHeader(actions.close, state.favorite, state.trackId != null, actions.favorite) {
                    LyricsToggleButton(state.trackId != null, actions.lyricsVisible, actions.lyrics)
                    IconButton(onClick = actions.palette) { StudioIcon(R.drawable.ic_more, "Tùy chọn Đang phát") }
                }
                MioNowPlaying(
                    PlaybackUi(id = state.trackId, title = state.title, artist = state.artist, album = state.album,
                        positionMs = if (known) state.positionMs.coerceIn(0, state.durationMs) else 0,
                        durationMs = if (known) state.durationMs else 0, playing = state.playing,
                        requested = state.requested, shuffled = state.shuffled, repeatOne = state.repeatOne,
                        seekEnabled = state.seekEnabled && known, timelineKnown = known,
                        playbackState = state.playbackState, error = state.error),
                    state.specs, actions, visualizerVisible = visible, lyricContent = lyricContent,
                    extraActions = {
                        IconButton(onClick = actions.queue) { StudioIcon(R.drawable.ic_queue, "Hàng đợi") }
                        actions.stop?.let { stop ->
                            IconButton(onClick = stop, enabled = state.trackId != null) { StudioIcon(R.drawable.ic_stop, "Dừng phát") }
                        }
                    },
                ) { modifier ->
                    BoxWithConstraints(modifier.background(appColors.surfaceContainerLow).testTag("mio-case"),
                        contentAlignment = Alignment.Center) {
                        val unit = minOf(maxWidth / 941, maxHeight / 553)
                        Box(Modifier.size(unit * 941, unit * 553).testTag("cassette-art")) {
                            MioTapeFace(state, packs, tapeSeek, unit, originY = 323)
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun MioTapeFace(state: CassetteScreenState, packs: State<TapePacks>, tapeSeek: Modifier,
    unit: Dp, originY: Int) {
    val colors = MaterialTheme.colorScheme
    val labelInk = Color(0xFF281A10)
    val title = state.title.ifBlank { "Chưa chọn bài" }
    Sprite(tapeBed, tapeBed.bounds.place(unit, originY))
    val winding by remember(packs) {
        derivedStateOf(structuralEqualityPolicy()) {
            // Fractions below an artwork pixel are invisible, so the bed only redraws
            // when the tape changes visibly. The spindle rotates independently each frame.
            val frame = packs.value
            (frame.left * 2).roundToInt() / 2f to (frame.right * 2).roundToInt() / 2f
        }
    }
    Spacer(tapeBed.bounds.place(unit, originY).clipToBounds().drawWithCache {
        val scale = unit.toPx()
        fun local(point: Offset) = (point - Offset(tapeBed.bounds.x.toFloat(), tapeBed.bounds.y.toFloat())) * scale
        val left = local(leftAxis)
        val right = local(rightAxis)
        val guides = listOf(local(Offset(444f, 719f)), local(Offset(501f, 719f)))
        val background = Brush.verticalGradient(listOf(Color(0xEA090909), Color(0xAA17100D), Color(0xED090909)))
        val path = Path()
        onDrawBehind {
            val leftRadius = winding.first * scale
            val rightRadius = winding.second * scale
            drawRect(background)
            for ((center, radius) in listOf(left to leftRadius, right to rightRadius)) {
                if (radius <= StudioTape.CORE * scale) continue
                drawCircle(Brush.radialGradient(0f to Color(0xFF17110E), .72f to Color(0xFF623A25),
                    .95f to Color(0xFF3C2318), 1f to Color(0xFF251710), center = center, radius = radius), radius, center)
                val core = StudioTape.CORE * scale
                for (winding in 0..13) {
                    drawCircle(Color(0xFFBB8A62).copy(alpha = if (winding % 3 == 0) .32f else .14f),
                        core + (radius - core) * winding / 13f, center, style = Stroke(.42.dp.toPx()))
                }
            }
            path.rewind()
            path.apply {
                val from = StudioTape.tangent(left, leftRadius, guides.first())
                val to = StudioTape.tangent(right, rightRadius, guides.last())
                moveTo(from.x, from.y)
                for (guide in guides) lineTo(guide.x, guide.y)
                lineTo(to.x, to.y)
            }
            drawPath(path, Color(0xFF170E0A), style = Stroke(4f * scale))
            drawPath(path, Color(0xFFAD764B), style = Stroke(1.5f * scale))
            for (guide in guides) {
                drawCircle(Color(0xFF272320), 8f * scale, guide)
                drawCircle(Color(0xFF8D8071), 4f * scale, guide)
            }
        }
    })
    StudioReel(leftReel, leftPivot, leftAxis, unit, originY) { packs.value.leftAngle }
    StudioReel(rightReel, rightPivot, rightAxis, unit, originY) { packs.value.rightAngle }
    Canvas(CassetteRect(89, 484, 768, 260).place(unit, originY)) {
        val rim = CornerRadius(5.dp.toPx())
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent,
            Color.White.copy(alpha = .035f)), endY = size.height), cornerRadius = rim)
        drawRoundRect(Color.White.copy(alpha = .19f), cornerRadius = rim, style = Stroke(.65.dp.toPx()))
    }
    Sprite(label, label.bounds.place(unit, originY).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
    Sprite(frame, frame.bounds.place(unit, originY).testTag("mio-window"))
    Box(CassetteRect(76, 374, 779, 105).place(unit, originY)
        .background(Brush.horizontalGradient(listOf(Color(0x18F5E9CF), Color(0x58FFF8E1), Color(0x00FFF8E1))))) {
        Canvas(Modifier.fillMaxHeight().width(unit * 86)) {
            val bands = listOf(Color(0xFFBA553B), Color(0xFFC87148), Color(0xFFBB8B4A))
            for ((i, ink) in bands.withIndex()) {
                val start = size.width * (.12f + .25f * i)
                val stripe = size.width * .16f
                drawPath(Path().apply {
                    moveTo(start + size.width * .20f, 0f)
                    lineTo(start + size.width * .20f + stripe, 0f)
                    lineTo(start + stripe, size.height)
                    lineTo(start, size.height)
                    close()
                }, ink)
            }
        }
        Row(Modifier.fillMaxSize().padding(start = unit * 108, end = unit * 32),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(title, Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge.copy(color = labelInk, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(11.sp, 28.sp, 1.sp))
            VerticalDivider(Modifier.height(unit * 48), color = labelInk.copy(alpha = .35f))
            Text("C-60", style = MaterialTheme.typography.titleMedium, color = labelInk, maxLines = 1)
        }
    }
    Box(CassetteRect(82, 487, 779, 268).place(unit, originY).then(tapeSeek))
    Row(CassetteRect(137, 777, 673, 55).place(unit, originY), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text("TYPE I / NORMAL", color = colors.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        HorizontalDivider(
            Modifier.weight(1f).padding(horizontal = 7.dp),
            color = colors.primary.copy(alpha = .5f),
        )
        Text("MIO STUDIO", color = colors.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun StudioReel(sprite: CassetteSprite, pivot: IntOffset, axis: Offset,
    unit: Dp, originY: Int, angle: () -> Float) {
    val reel = ImageBitmap.imageResource(sprite.image)
    val core = StudioTape.CORE
    val crop = 88
    Box(Modifier.offset(unit * (axis.x - core), unit * (axis.y - originY - core))
        .size(unit * core * 2f), contentAlignment = Alignment.Center) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = (size.minDimension / 2).coerceAtLeast(1f)
            val rim = Brush.radialGradient(
                .70f to Color(0xFF151210), .86f to Color(0xFF4B4136), .94f to Color(0xFF867663),
                1f to Color(0xFF201C17), center = center, radius = radius,
            )
            onDrawBehind { drawCircle(rim, radius, center) }
        })
        // Only the cached, circular inner bitmap rotates. The rim and winding stay in place.
        Spacer(Modifier.size(unit * core * 1.7f)
            .graphicsLayer {
                shape = CircleShape
                clip = true
                rotationZ = angle()
            }
            .drawWithCache {
                val srcOffset = IntOffset(pivot.x - crop, pivot.y - crop)
                val srcSize = IntSize(crop * 2, crop * 2)
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                onDrawBehind {
                    drawImage(reel, srcOffset = srcOffset, srcSize = srcSize, dstSize = dstSize,
                        filterQuality = FilterQuality.Medium)
                }
            })
    }
}
