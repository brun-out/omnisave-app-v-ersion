package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.FolderEntity
import com.example.data.local.ProjectMergeEntity
import com.example.data.model.AccentPalette
import com.example.data.model.BoardThemeMode
import com.example.data.model.EntryType
import com.example.data.model.WorkspacePreferences
import com.example.service.FileVaultManager
import com.example.ui.theme.CorkWarmEdge
import com.example.ui.theme.DarkSlateBase
import com.example.ui.theme.LocalOmniSaveBoardPalette
import com.example.ui.theme.MonochromeDarkBase
import com.example.ui.theme.OledPureBlack
import com.example.ui.theme.SilkscreenFontFamily
import com.example.ui.theme.TokyoNightBg
import com.example.ui.theme.TransparentGridDark
import com.example.ui.theme.TransparentGridLight
import java.io.File
import java.net.URI
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun OmniSaveBrandSticker(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_omnisave_sticker),
            contentDescription = "OmniSave retro floppy disk logo",
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit
        )
        Column {
            Text(
                text = "OmniSave",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = SilkscreenFontFamily,
                    fontWeight = FontWeight.Normal
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "∞ PINBOARD VAULT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PinboardBackgroundLayer(
    preferences: WorkspacePreferences,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (preferences.themeMode) {
            BoardThemeMode.DAYLIGHT_CORK -> {
                Image(
                    painter = painterResource(id = R.drawable.img_corkboard_texture_1796735839594),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    CorkWarmEdge.copy(alpha = 0.28f)
                                )
                            )
                        )
                )
            }
            BoardThemeMode.HIGH_CONTRAST_DARK -> {
                val bgBase = when {
                    preferences.pureBlackOled -> OledPureBlack
                    preferences.accentPalette == AccentPalette.TOKYO_NIGHT -> TokyoNightBg
                    preferences.accentPalette == AccentPalette.MONOCHROME -> MonochromeDarkBase
                    else -> DarkSlateBase
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBase)
                )
                if (!preferences.pureBlackOled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 28.dp.toPx()
                        val dotColor = Color.White.copy(alpha = 0.08f)
                        var y = step / 2f
                        while (y < size.height) {
                            var x = step / 2f
                            while (x < size.width) {
                                drawCircle(color = dotColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
                                x += step
                            }
                            y += step
                        }
                    }
                }
            }
            BoardThemeMode.TRANSPARENT -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cell = 20.dp.toPx()
                    val cols = (size.width / cell).toInt() + 1
                    val rows = (size.height / cell).toInt() + 1
                    for (r in 0..rows) {
                        for (c in 0..cols) {
                            val color = if ((r + c) % 2 == 0) TransparentGridLight else TransparentGridDark
                            drawRect(
                                color = color.copy(alpha = 0.55f),
                                topLeft = Offset(c * cell, r * cell),
                                size = androidx.compose.ui.geometry.Size(cell, cell)
                            )
                        }
                    }
                }
            }
            BoardThemeMode.CUSTOM_WALLPAPER -> {
                val path = preferences.customWallpaperPath
                if (!path.isNullOrBlank() && File(path).exists()) {
                    AsyncImage(
                        model = File(path),
                        contentDescription = "Custom pinboard wallpaper",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.14f))
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_corkboard_texture_1796735839594),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}

@Composable
fun RedThreadOverlay(
    entries: List<ArchiveEntryEntity>,
    merges: List<ProjectMergeEntity>,
    cardPinPositionsRoot: Map<Long, Offset>,
    overlayRootOrigin: Offset,
    modifier: Modifier = Modifier
) {
    val boardPalette = LocalOmniSaveBoardPalette.current
    if (merges.isEmpty() || entries.size < 2) return

    // Build pairs of pinned items connected by merged folders
    val mergedPairs = remember(entries, merges) {
        val pairs = mutableListOf<Pair<Long, Long>>()
        merges.forEach { merge ->
            val groupA = entries.filter { it.isPinned && it.folderId == merge.folderAId }
            val groupB = entries.filter { it.isPinned && it.folderId == merge.folderBId }
            if (groupA.isNotEmpty() && groupB.isNotEmpty()) {
                // Connect nearest representatives so visual threads remain crisp and uncluttered
                groupA.forEachIndexed { idx, a ->
                    val b = groupB[idx % groupB.size]
                    pairs.add(a.id to b.id)
                }
                if (groupB.size > groupA.size) {
                    for (idx in groupA.size until groupB.size) {
                        pairs.add(groupA.last().id to groupB[idx].id)
                    }
                }
            }
        }
        pairs.distinct()
    }

    if (mergedPairs.isEmpty()) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val threadColor = boardPalette.threadColor
        val shadowColor = Color.Black.copy(alpha = 0.25f)

        mergedPairs.forEach { (idA, idB) ->
            val rootA = cardPinPositionsRoot[idA] ?: return@forEach
            val rootB = cardPinPositionsRoot[idB] ?: return@forEach
            val start = rootA - overlayRootOrigin
            val end = rootB - overlayRootOrigin

            val midX = (start.x + end.x) / 2f
            val sag = max(24f, kotlin.math.abs(start.x - end.x) * 0.14f)
            val control = Offset(midX, max(start.y, end.y) + sag)

            // Shadow string
            val shadowPath = Path().apply {
                moveTo(start.x, start.y + 4f)
                quadraticTo(control.x, control.y + 6f, end.x, end.y + 4f)
            }
            drawPath(
                path = shadowPath,
                color = shadowColor,
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Primary twisted red thread
            val threadPath = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(control.x, control.y, end.x, end.y)
            }
            drawPath(
                path = threadPath,
                color = threadColor,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 3f), 0f)
                )
            )

            // Anchor knots at each pushpin
            drawCircle(color = threadColor, radius = 4.5.dp.toPx(), center = start)
            drawCircle(color = threadColor, radius = 4.5.dp.toPx(), center = end)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinnedArchiveCard(
    entry: ArchiveEntryEntity,
    folder: FolderEntity?,
    isConnectedByThread: Boolean,
    fileVaultManager: FileVaultManager,
    onCardClick: () -> Unit,
    onInspectClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onDragOffsetCommit: (Float, Float) -> Unit,
    onPinPositionMeasured: (Long, Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmniSaveBoardPalette.current
    val entryType = EntryType.fromName(entry.type)
    val basePaperColor = palette.stickyColors[entry.noteColorIndex.mod(palette.stickyColors.size)]
    val cardBg = if (entryType == EntryType.IMAGE || entryType == EntryType.LINK) {
        MaterialTheme.colorScheme.surface.copy(alpha = palette.frostedCardAlpha)
    } else {
        basePaperColor.copy(alpha = palette.frostedCardAlpha)
    }

    var dragX by remember(entry.id, entry.offsetX) { mutableStateOf(entry.offsetX) }
    var dragY by remember(entry.id, entry.offsetY) { mutableStateOf(entry.offsetY) }

    val tags = remember(entry.tagsCsv) {
        entry.tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    val pdfThumb by produceState<Bitmap?>(initialValue = null, entry.localFilePath, entry.type) {
        if (entryType == EntryType.PDF && !entry.localFilePath.isNullOrBlank()) {
            val pages = fileVaultManager.renderPdfPages(entry.localFilePath, maxPages = 1)
            value = pages.firstOrNull()
        }
    }

    Box(
        modifier = modifier
            .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
            .rotate(if (entry.isPinned) entry.tiltDegrees else 0f)
            .pointerInput(entry.id, entry.isPinned) {
                if (entry.isPinned) {
                    detectDragGesturesAfterLongPress(
                        onDragEnd = { onDragOffsetCommit(dragX, dragY) },
                        onDragCancel = { onDragOffsetCommit(dragX, dragY) },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragX = (dragX + dragAmount.x).coerceIn(-36f, 36f)
                            dragY = (dragY + dragAmount.y).coerceIn(-36f, 36f)
                        }
                    )
                }
            }
            .padding(top = 10.dp)
    ) {
        // Card body with Mihon-inspired crisp surface & tactile elevation
        val cardBgResolved = if (palette.isPureBlackOled && (entryType == EntryType.IMAGE || entryType == EntryType.LINK)) {
            com.example.ui.theme.OledElevatedSurface
        } else {
            cardBg
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (palette.isPureBlackOled) 0.dp else if (entry.isPinned) 8.dp else 2.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = Color.Black.copy(alpha = 0.25f)
                )
                .border(
                    width = if (isConnectedByThread) 1.5.dp else 1.dp,
                    color = if (isConnectedByThread) {
                        palette.threadColor.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = if (palette.isPureBlackOled) 0.85f else 0.35f)
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(onClick = onCardClick)
                .testTag("pin_card_${entry.id}"),
            color = cardBgResolved,
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header Row: Type Badge + Folder Badge + Star / Pin / Inspect
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TypeChipBadge(entryType = entryType)
                        if (folder != null) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(folder.colorHex).copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(folder.colorHex),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("star_btn_${entry.id}")
                        ) {
                            Icon(
                                imageVector = if (entry.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (entry.isStarred) "Unstar item" else "Star item",
                                tint = if (entry.isStarred) palette.starGold else palette.cardTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("pin_btn_${entry.id}")
                        ) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (entry.isPinned) "Unpin from board" else "Pin to board",
                                tint = if (entry.isPinned) palette.pushpinColor else palette.cardTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (entryType == EntryType.LINK) {
                            IconButton(
                                onClick = onInspectClick,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("inspect_link_btn_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreHoriz,
                                    contentDescription = "Inspect link note and history",
                                    tint = palette.cardTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Visual media preview for Image / PDF / Link OG card
                when (entryType) {
                    EntryType.IMAGE -> {
                        val imgPath = entry.localFilePath
                        if (!imgPath.isNullOrBlank() && File(imgPath).exists()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .padding(4.dp)
                            ) {
                                AsyncImage(
                                    model = File(imgPath),
                                    contentDescription = entry.title,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(4.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                    EntryType.PDF -> {
                        val bmp = pdfThumb
                        if (bmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF preview ${entry.title}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                    EntryType.LINK -> {
                        LinkPreviewBlock(entry = entry)
                    }
                    else -> Unit
                }

                // Title (Full UTF-8 Bangla/English support)
                Text(
                    text = entry.ogTitle?.takeIf { entryType == EntryType.LINK && it.isNotBlank() } ?: entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.cardTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Body preview or OG description / OCR snippet
                val snippet = when {
                    entryType == EntryType.LINK && !entry.ogDescription.isNullOrBlank() -> entry.ogDescription
                    entry.content.isNotBlank() -> entry.content
                    entry.ocrExtractedText.isNotBlank() -> entry.ocrExtractedText
                    else -> ""
                }
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        style = if (entryType == EntryType.PROMPT || entryType == EntryType.MARKDOWN) {
                            MaterialTheme.typography.bodySmall.copy(fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily)
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = palette.cardTextSecondary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // OCR background indicator
                if (entry.ocrStatus == "SCANNING") {
                    Text(
                        text = "Scanning OCR tags...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Tags row
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tags.take(4).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.cardTextPrimary.copy(alpha = 0.08f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.cardTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Physical Pushpin at top-center (anchored for red threads)
        if (entry.isPinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-8).dp)
                    .size(20.dp)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        val center = Offset(
                            pos.x + coords.size.width / 2f,
                            pos.y + coords.size.height / 2f
                        )
                        onPinPositionMeasured(entry.id, center)
                    }
            ) {
                // Drop shadow
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f))
                )
                // Pin head
                val pinColor = if (entry.isStarred) palette.starGold else palette.pushpinColor
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 0.85f), pinColor),
                                center = Offset(5f, 5f),
                                radius = 14f
                            )
                        )
                        .border(1.dp, Color.Black.copy(alpha = 0.2f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun LinkPreviewBlock(entry: ArchiveEntryEntity) {
    val host = remember(entry.url) {
        runCatching { URI(entry.url ?: "").host?.removePrefix("www.") ?: "external link" }
            .getOrDefault("external link")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
    ) {
        if (!entry.ogImageUrl.isNullOrBlank()) {
            AsyncImage(
                model = entry.ogImageUrl,
                contentDescription = entry.ogTitle ?: entry.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                contentScale = ContentScale.Crop
            )
        } else if (!entry.url.isNullOrBlank()) {
            // Graceful fallback strip when thumbnail extraction is unavailable
            Text(
                text = entry.url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!entry.ogFaviconUrl.isNullOrBlank()) {
                AsyncImage(
                    model = entry.ogFaviconUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = host,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open link",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun TypeChipBadge(entryType: EntryType) {
    val icon = when (entryType) {
        EntryType.AI_CHAT, EntryType.PROMPT -> Icons.Filled.AutoAwesome
        EntryType.LINK -> Icons.Filled.Link
        EntryType.IMAGE -> Icons.Filled.Image
        EntryType.PDF -> Icons.Filled.PictureAsPdf
        else -> Icons.Filled.Description
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = entryType.shortBadge,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
