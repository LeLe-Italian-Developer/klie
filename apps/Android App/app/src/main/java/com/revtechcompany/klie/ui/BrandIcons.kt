package com.revtechcompany.klie.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

// Shared HTML-entity decoder (mirrors Swift String.htmlDecoded).
internal fun String.htmlDecoded(): String {
    var s = this
    val entities = listOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"",
        "&#x27;" to "'", "&#39;" to "'", "&#x2F;" to "/", "&apos;" to "'"
    )
    for ((k, v) in entities) s = s.replace(k, v)
    if (s.contains("&#")) s = s.replace(Regex("&#\\d+;"), "")
    return s
}

// Brand icons from thesvg.org (exact artwork, parsed with Compose PathParser).
object BrandIcons {
    // thesvg.org/icons/github (white "dark" variant), 16x16 box (transform baked).
    private const val GithubPath =
        "M8 0C3.58 0 0 3.58 0 8C0 11.54 2.29 14.53 5.47 15.59C5.87 15.66 6.02 15.42 6.02 15.21C6.02 15.02 6.01 14.39 6.01 13.72C4 14.09 3.48 13.23 3.32 12.78C3.23 12.55 2.84 11.84 2.5 11.65C2.22 11.5 1.82 11.13 2.49 11.12C3.12 11.11 3.57 11.7 3.72 11.94C4.44 13.15 5.59 12.81 6.05 12.6C6.12 12.08 6.33 11.73 6.56 11.53C4.78 11.33 2.92 10.64 2.92 7.58C2.92 6.71 3.23 5.99 3.74 5.43C3.66 5.23 3.38 4.41 3.82 3.31C3.82 3.31 4.49 3.1 6.02 4.13C6.66 3.95 7.34 3.86 8.02 3.86C8.7 3.86 9.38 3.95 10.02 4.13C11.55 3.09 12.22 3.31 12.22 3.31C12.66 4.41 12.38 5.23 12.3 5.43C12.81 5.99 13.12 6.7 13.12 7.58C13.12 10.65 11.25 11.33 9.47 11.53C9.76 11.78 10.01 12.26 10.01 13.01C10.01 14.08 10 14.94 10 15.21C10 15.42 10.15 15.67 10.55 15.59C13.71 14.53 16 11.53 16 8C16 3.58 12.42 0 8 0Z"
    private const val XPath =
        "M18.244 2.25h3.308l-7.227 8.26 8.502 11.24H16.17l-5.214-6.817L4.99 21.75H1.68l7.73-8.835L1.254 2.25H8.08l4.713 6.231zm-1.161 17.52h1.833L7.084 4.126H5.117z"
    // thesvg.org/icons/discord, 256x199 viewport.
    private const val DiscordPath =
        "M216.856 16.597A208.502 208.502 0 0 0 164.042 0c-2.275 4.113-4.933 9.645-6.766 14.046-19.692-2.961-39.203-2.961-58.533 0-1.832-4.4-4.55-9.933-6.846-14.046a207.809 207.809 0 0 0-52.855 16.638C5.618 67.147-3.443 116.4 1.087 164.956c22.169 16.555 43.653 26.612 64.775 33.193A161.094 161.094 0 0 0 79.735 175.3a136.413 136.413 0 0 1-21.846-10.632 108.636 108.636 0 0 0 5.356-4.237c42.122 19.702 87.89 19.702 129.51 0a131.66 131.66 0 0 0 5.355 4.237 136.07 136.07 0 0 1-21.886 10.653c4.006 8.02 8.638 15.67 13.873 22.848 21.142-6.58 42.646-16.637 64.815-33.213 5.316-56.288-9.08-105.09-38.056-148.36ZM85.474 135.095c-12.645 0-23.015-11.805-23.015-26.18s10.149-26.2 23.015-26.2c12.867 0 23.236 11.804 23.015 26.2.02 14.375-10.148 26.18-23.015 26.18Zm85.051 0c-12.645 0-23.014-11.805-23.014-26.18s10.148-26.2 23.014-26.2c12.867 0 23.236 11.804 23.015 26.2 0 14.375-10.148 26.18-23.015 26.18Z"

    val Github: ImageVector
        get() = buildBrandIcon("github", 16f, 16f, GithubPath)
    val X: ImageVector
        get() = buildBrandIcon("x", 24f, 24f, XPath)
    val Discord: ImageVector
        get() = buildBrandIcon("discord", 256f, 199f, DiscordPath)

    private fun buildBrandIcon(
        name: String,
        viewportW: Float,
        viewportH: Float,
        pathData: String
    ): ImageVector {
        val nodes = PathParser().parsePathString(pathData).toNodes()
        val aspect = viewportW / viewportH
        val defW = if (aspect >= 1f) 24.dp else (24f * aspect).dp
        val defH = if (aspect >= 1f) (24f / aspect).dp else 24.dp
        return ImageVector.Builder(
            name = name,
            defaultWidth = defW,
            defaultHeight = defH,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        ).addPath(
            pathData = nodes,
            fill = androidx.compose.ui.graphics.SolidColor(Color.White.copy(alpha = 0.85f))
        ).build()
    }
}

// Klie cloud logo: closed Catmull-Rom spline through 36 points sampled from the
// reference cloud's lobe union (400x350 box). White stroke, transparent fill.
@Composable
fun KlieLogo(
    modifier: Modifier = Modifier,
    lineWidth: Dp = 14.dp,
    color: Color = Color.White
) {
    val pts = remember {
        listOf(
            0.963 to 0.5143, 0.963 to 0.6051, 0.9327 to 0.6891, 0.876 to 0.7541,
            0.7997 to 0.7897, 0.7352 to 0.8176, 0.6849 to 0.8556, 0.6256 to 0.8695,
            0.5654 to 0.8569, 0.5125 to 0.8235, 0.4619 to 0.8421, 0.4067 to 0.8465,
            0.3538 to 0.8284, 0.3011 to 0.8022, 0.2153 to 0.7993, 0.1421 to 0.7587,
            0.0909 to 0.6896, 0.0681 to 0.6038, 0.0768 to 0.5143, 0.117 to 0.4346,
            0.1848 to 0.378, 0.2076 to 0.3131, 0.2332 to 0.2464, 0.276 to 0.1922,
            0.3316 to 0.1562, 0.3939 to 0.142, 0.4548 to 0.1401, 0.5125 to 0.0996,
            0.5796 to 0.0794, 0.6495 to 0.0843, 0.7147 to 0.1141, 0.7683 to 0.1659,
            0.8048 to 0.234, 0.8207 to 0.3109, 0.8743 to 0.3638, 0.9324 to 0.4297
        )
    }
    Canvas(modifier = modifier) {
        val boxW = 400f
        val boxH = 350f
        val s = minOf(size.width / boxW, size.height / boxH)
        val ox = (size.width - boxW * s) / 2f
        val oy = (size.height - boxH * s) / 2f
        val p = pts.map { (fx, fy) -> Offset(ox + fx.toFloat() * boxW * s, oy + fy.toFloat() * boxH * s) }
        val n = p.size
        val path = Path()
        path.moveTo(p[0].x, p[0].y)
        for (i in 0 until n) {
            val p0 = p[(i - 1 + n) % n]
            val p1 = p[i]
            val p2 = p[(i + 1) % n]
            val p3 = p[(i + 2) % n]
            path.cubicTo(
                p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                p2.x, p2.y
            )
        }
        path.close()
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = lineWidth.toPx() * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

enum class BrandIconKind(val url: String) {
    Github("https://github.com/LeLe-Italian-Developer/klie.git"),
    X("https://x.com/revtechcompany"),
    Discord("https://discord.gg/cnWcE8sSue")
}

// Sidebar social button: 16dp glyph in a 36dp ring button, opens links externally.
@Composable
fun SocialLinkButton(
    kind: BrandIconKind,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val icon = when (kind) {
        BrandIconKind.Github -> BrandIcons.Github
        BrandIconKind.X -> BrandIcons.X
        BrandIconKind.Discord -> BrandIcons.Discord
    }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW, kind.url.toUri())
                context.startActivity(intent)
            },
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.size(36.dp)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.1f),
                style = Stroke(width = 1.dp.toPx())
            )
        }
        androidx.compose.foundation.Image(
            imageVector = icon,
            contentDescription = kind.name,
            modifier = Modifier.size(16.dp)
        )
    }
}
