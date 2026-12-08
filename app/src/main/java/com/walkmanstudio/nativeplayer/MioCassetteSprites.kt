// SPDX-License-Identifier: GPL-3.0-or-later
package com.walkmanstudio.nativeplayer

import androidx.compose.ui.platform.testTag
import androidx.annotation.DrawableRes
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private val housing = CassetteSprite(R.drawable.mio_cassette_housing_clean_plate, CassetteRect(0, 0, 941, 1672))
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
private val previousKey = CassetteSprite(R.drawable.mio_cassette_key_previous, CassetteRect(78, 1229, 181, 165))
private val stopKey = CassetteSprite(R.drawable.mio_cassette_key_stop, CassetteRect(272, 1229, 183, 165))
private val playKey = CassetteSprite(R.drawable.mio_cassette_key_pause, CassetteRect(466, 1229, 194, 165))
private val nextKey = CassetteSprite(R.drawable.mio_cassette_key_next, CassetteRect(672, 1229, 181, 165))

private fun CassetteRect.place(unit: Dp, originY: Int = 0) = Modifier.offset(unit * x, unit * (y - originY)).size(unit * width, unit * height)

@Composable
private fun Sprite(sprite: CassetteSprite, modifier: Modifier) {
    Image(painterResource(sprite.image), contentDescription = null, modifier = modifier, contentScale = ContentScale.FillBounds)
}

@Composable
internal fun MioCassetteSprites(
    state: CassetteScreenState, actions: CassetteActions, packs: State<TapePacks>,
    tapeSeek: Modifier, seek: @Composable (Boolean) -> Unit, visible: Boolean = true,
    appColors: ColorScheme = MaterialTheme.colorScheme,
) {
    val colors = MaterialTheme.colorScheme
    val title = state.title.ifBlank { "Chưa chọn bài" }
    val radial = LocalSpectrumOptions.current.style == MioSpectrumStyle.RADIAL
    BoxWithConstraints(Modifier.fillMaxSize().background(appColors.background).clipToBounds()) {
        // Keep the approved 390 dp portrait scale on large phones. On short
        // windows, scroll before shrinking the hardware below a usable width.
        if (maxWidth > maxHeight) {
            MioLandscapeCassette(state, actions, packs, tapeSeek, seek, visible, appColors)
            return@BoxWithConstraints
        }
        val canvasWidth = minOf((maxWidth - 16.dp).coerceAtLeast(1.dp), 390.dp,
            (maxHeight * (941f / 1672f)).coerceAtLeast(300.dp))
        val unit = canvasWidth / 941
        val canvasHeight = unit * 1672
        val top = ((maxHeight - canvasHeight).coerceAtLeast(0.dp) * .42f).coerceAtMost(40.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.requiredWidth(canvasWidth).height(canvasHeight)) {
                Sprite(housing, housing.bounds.place(unit).drawWithContent {
                    val shape = Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(
                            left = unit.toPx() * 20, top = unit.toPx() * 154,
                            right = unit.toPx() * 920, bottom = unit.toPx() * 1603,
                            radiusX = unit.toPx() * 48, radiusY = unit.toPx() * 48,
                        ))
                    }
                    clipPath(shape) { this@drawWithContent.drawContent() }
                })
                Spacer(CassetteRect(20, 154, 900, 1449).place(unit).testTag("mio-case"))
                MioTapeFace(state, packs, tapeSeek, unit, originY = 0)

                val latched = CassetteKeyModel.latched(state.requested, state.playbackState)
                SpriteKey(previousKey, unit, "Bài trước", actions.previous)
                SpriteKey(stopKey, unit, "Dừng phát", actions.stop)
                SpriteKey(playKey, unit, if (latched) "Tạm dừng" else "Phát", actions.toggle,
                    if (latched) R.drawable.ic_pause else R.drawable.ic_play)
                SpriteKey(nextKey, unit, "Bài tiếp", actions.next)

                val displayWidth = if (radial) 510 else 711
                Row(CassetteRect(115, 975, displayWidth, 100).place(unit), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(title, style = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(10.sp, 18.sp, 1.sp))
                        BasicText(state.artist, style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(8.sp, 13.sp, 1.sp))
                    }
                    if (!radial) MioSpectrum(state.playing && visible, Modifier.width(unit * 324).height(unit * 91))
                }
                Spacer(CassetteRect(64, 1229, 800, 165).place(unit).testTag("mio-key-row"))
                Box(Modifier.offset(unit * 110, unit * 1042).width(unit * (if (radial) 480 else 724))) { seek(false) }
                if (radial) {
                    MioSpectrum(state.playing && visible, CassetteRect(639, 963, 189, 189).place(unit))
                }

                Row(Modifier.offset(unit * 78, unit * 1440).width(unit * 785), horizontalArrangement = Arrangement.SpaceBetween) {
                    MioCassetteUtilities(state, actions)
                }
                CompositionLocalProvider(LocalContentColor provides appColors.onBackground) {
                    Row(Modifier.offset(y = unit * 28).fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = actions.close) { StudioIcon(R.drawable.ic_expand, "Trở lại") }
                        Text("Retro Studio", style = MaterialTheme.typography.titleMedium,
                            color = appColors.onBackground, maxLines = 1)
                        Row {
                            IconButton(onClick = actions.lyrics, enabled = state.trackId != null) { StudioIcon(R.drawable.ic_mio_note, "Lời bài hát và thông tin") }
                            IconButton(onClick = actions.palette) { StudioIcon(R.drawable.ic_more, "Tùy chọn Retro") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MioLandscapeCassette(state: CassetteScreenState, actions: CassetteActions, packs: State<TapePacks>,
    tapeSeek: Modifier, seek: @Composable (Boolean) -> Unit, visible: Boolean, appColors: ColorScheme) {
    val colors = MaterialTheme.colorScheme
    val latched = CassetteKeyModel.latched(state.requested, state.playbackState)
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp).testTag("mio-landscape-deck"),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MaterialTheme(colorScheme = appColors) {
            CompositionLocalProvider(LocalContentColor provides appColors.onBackground) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.close) { StudioIcon(R.drawable.ic_expand, "Trở lại") }
                Text("Retro Studio", Modifier.weight(1f), color = appColors.onBackground, maxLines = 1,
                    style = MaterialTheme.typography.titleMedium, overflow = TextOverflow.Ellipsis)
                MioCassetteUtilities(state, actions)
                IconButton(onClick = actions.lyrics, enabled = state.trackId != null) { StudioIcon(R.drawable.ic_mio_note, "Lời bài hát và thông tin") }
                IconButton(onClick = actions.palette) { StudioIcon(R.drawable.ic_more, "Tùy chọn Retro") }
            }
            }
        }
        val panelShape = RoundedCornerShape(15.dp)
        Row(Modifier.fillMaxWidth().weight(1f).clip(panelShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF47413A), Color(0xFF22201E), Color(0xFF302A24))))
            .border(1.dp, colors.primary.copy(alpha = .40f), panelShape).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1.45f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val unit = minOf(maxWidth / 941, maxHeight / 553)
                Box(Modifier.size(unit * 941, unit * 553).clipToBounds()) {
                    MioTapeFace(state, packs, tapeSeek, unit, originY = 323)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E0E0E)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(state.title.ifBlank { "Chưa chọn bài" }, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(state.artist, state.album).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                MioSpectrum(state.playing && visible, Modifier.weight(1f).fillMaxWidth())
                seek(true)
            }
        }
        Row(Modifier.fillMaxWidth().height(56.dp).testTag("mio-key-row"),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            MioCassetteKey(previousKey, "Bài trước", actions.previous, Modifier.weight(1f).fillMaxHeight(), R.drawable.ic_previous)
            MioCassetteKey(stopKey, "Dừng phát", actions.stop, Modifier.weight(1f).fillMaxHeight(), R.drawable.ic_stop)
            MioCassetteKey(playKey, if (latched) "Tạm dừng" else "Phát", actions.toggle,
                Modifier.weight(1f).fillMaxHeight(), if (latched) R.drawable.ic_pause else R.drawable.ic_play)
            MioCassetteKey(nextKey, "Bài tiếp", actions.next, Modifier.weight(1f).fillMaxHeight(), R.drawable.ic_next)
        }
    }
}

@Composable
private fun MioCassetteUtilities(state: CassetteScreenState, actions: CassetteActions) {
    IconButton(onClick = actions.queue) { StudioIcon(R.drawable.ic_queue, "Hàng đợi") }
    IconButton(onClick = actions.sound) { StudioIcon(R.drawable.ic_audio_controls, "Cài đặt âm thanh") }
    IconToggleButton(state.favorite, { actions.favorite() }) {
        StudioIcon(if (state.favorite) R.drawable.ic_favorite else R.drawable.ic_mio_heart, "Yêu thích bài hát")
    }
    IconToggleButton(state.shuffled, { actions.shuffle() }) { StudioIcon(R.drawable.ic_shuffle, "Ngẫu nhiên") }
    IconToggleButton(state.repeatOne, { actions.repeat() }) { StudioIcon(R.drawable.ic_repeat, "Lặp một bài") }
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

@Composable
private fun SpriteKey(sprite: CassetteSprite, unit: Dp, description: String, action: (() -> Unit)?, @DrawableRes icon: Int? = null) {
    val bounds = sprite.bounds
    val width = maxOf(48.dp, unit * bounds.width)
    val height = maxOf(48.dp, unit * bounds.height)
    MioCassetteKey(sprite, description, action, Modifier.offset(unit * (bounds.x + bounds.width / 2f) - width / 2,
        unit * (bounds.y + bounds.height / 2f) - height / 2).size(width, height), icon,
        Modifier.size(unit * bounds.width, unit * bounds.height))
}

@Composable
private fun MioCassetteKey(sprite: CassetteSprite, description: String, action: (() -> Unit)?,
    modifier: Modifier, @DrawableRes icon: Int? = null, texture: Modifier? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val view = LocalView.current
    Box(modifier.clickable(interaction, indication = null, enabled = action != null, role = Role.Button) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            action?.invoke()
        }
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        val brass = sprite == playKey
        val keyShape = RoundedCornerShape(7.dp)
        val surface = texture ?: Modifier.fillMaxSize().clip(keyShape).background(Brush.verticalGradient(
            if (brass) listOf(Color(0xFFF3CE93), Color(0xFFA36C38), Color(0xFF614021))
            else listOf(Color(0xFF635C51), Color(0xFF292725), Color(0xFF171717))
        )).border(1.dp, Color(0xFFAB967A), keyShape)
        Box(surface.graphicsLayer {
            translationY = if (pressed) 1.5.dp.toPx() else 0f
            alpha = if (pressed) .78f else 1f
        }, contentAlignment = Alignment.Center) {
            if (texture != null) Sprite(sprite, Modifier.matchParentSize())
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(27.dp),
                tint = if (brass) Color(0xFF281A10) else Color(0xFFF3E6D4))
        }
    }
}
