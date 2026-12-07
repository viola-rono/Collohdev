package com.developersforrum.company.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import com.developersforrum.company.app.ui.theme.JetBrainsMonoFamily
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PostBackgroundCategory {
    IMAGE, GRADIENT, SOLID
}

data class PostBackgroundOption(
    val id: String,
    val label: String,
    val category: PostBackgroundCategory
)

data class PostFontOption(
    val id: String,
    val label: String,
    val fontFamily: FontFamily
)

object CreatePostCatalog {

    // Exactly 15 distinct backgrounds: 5 artwork scenes + 5 gradients + 5 solids
    val backgrounds: List<PostBackgroundOption> = listOf(
        // 5 Image / Procedural Artwork Scenes
        PostBackgroundOption("bg_sunset", "Crimson Dusk", PostBackgroundCategory.IMAGE),
        PostBackgroundOption("bg_aurora", "Aurora Grid", PostBackgroundCategory.IMAGE),
        PostBackgroundOption("bg_ocean", "Midnight Tide", PostBackgroundCategory.IMAGE),
        PostBackgroundOption("bg_circuit", "Cyber Node", PostBackgroundCategory.IMAGE),
        PostBackgroundOption("bg_forest", "Alpine Mist", PostBackgroundCategory.IMAGE),
        // 5 Gradients
        PostBackgroundOption("grad_crimson", "Crimson", PostBackgroundCategory.GRADIENT),
        PostBackgroundOption("grad_violet", "Violet", PostBackgroundCategory.GRADIENT),
        PostBackgroundOption("grad_cobalt", "Cobalt", PostBackgroundCategory.GRADIENT),
        PostBackgroundOption("grad_ember", "Ember", PostBackgroundCategory.GRADIENT),
        PostBackgroundOption("grad_slate", "Obsidian", PostBackgroundCategory.GRADIENT),
        // 5 Solids
        PostBackgroundOption("solid_crimson", "DevHub Red", PostBackgroundCategory.SOLID),
        PostBackgroundOption("solid_obsidian", "Pitch Black", PostBackgroundCategory.SOLID),
        PostBackgroundOption("solid_royal", "Royal Blue", PostBackgroundCategory.SOLID),
        PostBackgroundOption("solid_teal", "Deep Teal", PostBackgroundCategory.SOLID),
        PostBackgroundOption("solid_charcoal", "Graphite", PostBackgroundCategory.SOLID)
    )

    val textColors: List<String> = listOf(
        "#FFFFFF",
        "#111318",
        "#E51A24",
        "#F59E0B",
        "#10B981",
        "#38BDF8",
        "#A78BFA",
        "#F472B6",
        "#FB7185",
        "#D4D4D8"
    )

    val fonts: List<PostFontOption> = listOf(
        PostFontOption("jakarta", "Jakarta Sans", PlusJakartaSansFamily),
        PostFontOption("inter", "Clean Sans", FontFamily.SansSerif),
        PostFontOption("serif", "Editorial Serif", FontFamily.Serif),
        PostFontOption("mono", "Code Mono", JetBrainsMonoFamily),
        PostFontOption("cursive", "Handwritten", FontFamily.Cursive),
        PostFontOption("display", "Bold Display", PlusJakartaSansFamily)
    )

    val fontSizes: List<Pair<String, Int>> = listOf(
        "Small" to 15,
        "Medium" to 18,
        "Large" to 22,
        "Display" to 26
    )

    fun resolveFontFamily(fontId: String): FontFamily {
        return fonts.firstOrNull { it.id == fontId }?.fontFamily ?: PlusJakartaSansFamily
    }
}

@Composable
fun PostBackgroundArtwork(
    backgroundId: String,
    modifier: Modifier = Modifier
) {
    when (backgroundId) {
        "bg_sunset" -> Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF991B1B), Color(0xFFEA580C), Color(0xFF1F1726))
                )
            )
            drawCircle(
                color = Color(0xFFFED7AA).copy(alpha = 0.85f),
                radius = size.minDimension * 0.22f,
                center = Offset(size.width * 0.56f, size.height * 0.42f)
            )
            val mountain1 = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, size.height * 0.68f)
                lineTo(size.width * 0.38f, size.height * 0.48f)
                lineTo(size.width * 0.72f, size.height * 0.66f)
                lineTo(size.width, size.height * 0.52f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(mountain1, color = Color(0xFF2B1722).copy(alpha = 0.88f))
            val mountain2 = Path().apply {
                moveTo(0f, size.height)
                lineTo(size.width * 0.28f, size.height * 0.62f)
                lineTo(size.width * 0.68f, size.height * 0.78f)
                lineTo(size.width, size.height * 0.60f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(mountain2, color = Color(0xFF120B12).copy(alpha = 0.94f))
        }

        "bg_aurora" -> Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.linearGradient(
                    listOf(Color(0xFF061523), Color(0xFF0F3D3E), Color(0xFF1B1040))
                )
            )
            val wave1 = Path().apply {
                moveTo(0f, size.height * 0.55f)
                cubicTo(
                    size.width * 0.35f, size.height * 0.15f,
                    size.width * 0.65f, size.height * 0.85f,
                    size.width, size.height * 0.32f
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                wave1,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF10B981).copy(alpha = 0.38f), Color(0xFF38BDF8).copy(alpha = 0.32f))
                )
            )
        }

        "bg_ocean" -> Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF0A192F), Color(0xFF0369A1), Color(0xFF0C4A6E))
                )
            )
            for (i in 0..3) {
                val y = size.height * (0.45f + i * 0.14f)
                val p = Path().apply {
                    moveTo(0f, y)
                    quadraticTo(size.width * 0.5f, y - size.height * 0.10f, size.width, y)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(p, color = Color(0xFF38BDF8).copy(alpha = 0.12f + i * 0.06f))
            }
        }

        "bg_circuit" -> Canvas(modifier = modifier) {
            drawRect(Color(0xFF0B0F17))
            val accent = Color(0xFF38BDF8).copy(alpha = 0.34f)
            val step = size.minDimension / 4f
            var x = step * 0.5f
            while (x < size.width) {
                drawLine(accent, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.4f)
                x += step
            }
            var y = step * 0.5f
            while (y < size.height) {
                drawLine(accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.4f)
                y += step
            }
            drawCircle(
                color = Color(0xFF94A3B8).copy(alpha = 0.55f),
                radius = size.minDimension * 0.16f,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = Color(0xFFE2E8F0).copy(alpha = 0.8f),
                radius = size.minDimension * 0.05f
            )
        }

        "bg_forest" -> Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF0F291E), Color(0xFF14532D), Color(0xFF091A14))
                )
            )
            val hill = Path().apply {
                moveTo(0f, size.height)
                lineTo(size.width * 0.22f, size.height * 0.45f)
                lineTo(size.width * 0.52f, size.height * 0.65f)
                lineTo(size.width * 0.82f, size.height * 0.38f)
                lineTo(size.width, size.height * 0.60f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(hill, color = Color(0xFF052E16).copy(alpha = 0.88f))
        }

        "grad_crimson" -> Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF7B050C), Color(0xFFDC1922), Color(0xFFF43F5E)))
            )
        )
        "grad_violet" -> Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF4C1D95), Color(0xFF7C3AED), Color(0xFFDB2777)))
            )
        )
        "grad_cobalt" -> Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF1E3A8A), Color(0xFF2563EB), Color(0xFF06B6D4)))
            )
        )
        "grad_ember" -> Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF9A3412), Color(0xFFEA580C), Color(0xFFF59E0B)))
            )
        )
        "grad_slate" -> Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF09090B), Color(0xFF27272A), Color(0xFF3F3F46)))
            )
        )

        "solid_crimson" -> Box(modifier = modifier.background(Color(0xFFB30E17)))
        "solid_obsidian" -> Box(modifier = modifier.background(Color(0xFF0D0D11)))
        "solid_royal" -> Box(modifier = modifier.background(Color(0xFF1D4ED8)))
        "solid_teal" -> Box(modifier = modifier.background(Color(0xFF0F766E)))
        "solid_charcoal" -> Box(modifier = modifier.background(Color(0xFF27272A)))

        else -> Box(modifier = modifier.fillMaxSize())
    }
}

@Composable
fun LocalMediaBitmapImage(
    filePath: String?,
    contentDescription: String?,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = filePath) {
        value = if (filePath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(filePath) }.getOrNull()
            }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier)
    }
}
