package com.deck.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Плитка программы в выбранном стиле */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(style: TileStyle, name: String, icon: ImageBitmap?, enabled: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val card = style == TileStyle.CARDS || style == TileStyle.LARGE || style == TileStyle.LIST
    val shape = RoundedCornerShape(if (style == TileStyle.LIST) 18.dp else 24.dp)
    val base = Modifier.fillMaxWidth().height(style.height.dp).clip(shape)
        .then(if (card) Modifier.background(Panel) else Modifier)
        .combinedClickable(enabled = enabled, onLongClick = onLong, onClick = onClick)

    if (style == TileStyle.LIST) {
        Row(base.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(name, icon, 36)
            Spacer(Modifier.width(14.dp))
            Text(name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    Column(base.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        when (style) {
            TileStyle.LARGE -> Box(Modifier.semantics { contentDescription = name }) { AppIcon(name, icon, 64) }
            TileStyle.CIRCLES -> Box(Modifier.size(82.dp).clip(CircleShape).background(Panel), contentAlignment = Alignment.Center) { AppIcon(name, icon, 44) }
            TileStyle.ICONS -> AppIcon(name, icon, 64)
            else -> AppIcon(name, icon, 48)
        }
        if (style != TileStyle.LARGE) {
            Spacer(Modifier.height(if (style == TileStyle.CARDS) 10.dp else 6.dp))
            Text(name, fontSize = 13.sp, color = TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

enum class Link { ON, WAIT, OFF }

private val Green = Color(0xFF4FBF73)
private val Amber = Color(0xFFE5A63A)

/** Значок подключения: зелёная точка — есть связь, жёлтая — ищу, без точки — не настроено */
@Composable
fun LinkIcon(icon: ImageVector, desc: String, state: Link, progress: Float? = null, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Panel).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (progress != null) CircularProgressIndicator({ progress }, Modifier.size(48.dp), color = Accent, strokeWidth = 3.dp, trackColor = Panel2)
        Icon(icon, desc, Modifier.size(24.dp), tint = if (state == Link.ON) Ink else TextDim)
        if (state != Link.OFF) Box(
            Modifier.offset(12.dp, (-12).dp).size(13.dp).clip(CircleShape).background(Panel).padding(2.dp)
                .clip(CircleShape).background(if (state == Link.ON) Green else Amber)
        )
    }
}
