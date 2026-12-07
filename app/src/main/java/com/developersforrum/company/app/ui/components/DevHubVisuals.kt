package com.developersforrum.company.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersforrum.company.app.ui.icons.LucideIcons
import com.developersforrum.company.app.ui.theme.DevHubPalette
import com.developersforrum.company.app.ui.theme.PlusJakartaSansFamily
import com.example.R

@Composable
fun DevHubWaveBackdrop(
    showLaptopOnBottomWave: Boolean,
    modifier: Modifier = Modifier
) {
    val laptopCd = stringResource(R.string.cd_laptop_illustration)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DevHubPalette.CanvasBackground)
    ) {
        // Subtle atmospheric blush bokeh circles matching reference backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                color = Color(0xFFFADCE1).copy(alpha = 0.45f),
                radius = w * 0.16f,
                center = Offset(w * 0.02f, h * 0.25f)
            )
            drawCircle(
                color = Color(0xFFFADCE1).copy(alpha = 0.40f),
                radius = w * 0.12f,
                center = Offset(w * 0.98f, h * 0.24f)
            )
            drawCircle(
                color = Color(0xFFFADCE1).copy(alpha = 0.35f),
                radius = w * 0.18f,
                center = Offset(w * 0.90f, h * 0.80f)
            )

            // Top sweeping layered crimson waves
            val topBack = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.095f)
                cubicTo(w * 0.65f, h * 0.155f, w * 0.32f, h * 0.055f, 0f, h * 0.135f)
                close()
            }
            drawPath(
                path = topBack,
                brush = Brush.linearGradient(
                    colors = listOf(DevHubPalette.WaveLight, DevHubPalette.CrimsonBright),
                    start = Offset(0f, 0f),
                    end = Offset(w, h * 0.14f)
                )
            )

            val topMid = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.055f)
                cubicTo(w * 0.70f, h * 0.115f, w * 0.35f, h * 0.045f, 0f, h * 0.112f)
                close()
            }
            drawPath(
                path = topMid,
                brush = Brush.linearGradient(
                    colors = listOf(DevHubPalette.CrimsonDeep, DevHubPalette.WaveMid),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.9f, h * 0.10f)
                )
            )

            val topDiagonalHighlight = Path().apply {
                moveTo(w * 0.32f, 0f)
                lineTo(w * 0.68f, 0f)
                lineTo(w * 0.34f, h * 0.09f)
                lineTo(0f, h * 0.105f)
                lineTo(0f, h * 0.06f)
                close()
            }
            drawPath(
                path = topDiagonalHighlight,
                color = Color(0xFFE01F28).copy(alpha = 0.25f)
            )

            // Bottom sweeping layered crimson waves
            val bottomLight = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.875f)
                cubicTo(w * 0.24f, h * 0.82f, w * 0.56f, h * 0.935f, w, h * 0.855f)
                lineTo(w, h)
                close()
            }
            drawPath(
                path = bottomLight,
                brush = Brush.linearGradient(
                    colors = listOf(DevHubPalette.CrimsonBright, DevHubPalette.WaveMid),
                    start = Offset(0f, h * 0.86f),
                    end = Offset(w, h)
                )
            )

            val bottomDeep = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.915f)
                cubicTo(w * 0.28f, h * 0.85f, w * 0.62f, h * 0.96f, w, h * 0.895f)
                lineTo(w, h)
                close()
            }
            drawPath(
                path = bottomDeep,
                brush = Brush.linearGradient(
                    colors = listOf(DevHubPalette.CrimsonDeep, Color(0xFF5D0308)),
                    start = Offset(0f, h * 0.90f),
                    end = Offset(w, h)
                )
            )
        }

        if (showLaptopOnBottomWave) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxWidth(0.58f)
                    .height(132.dp)
                    .semantics { contentDescription = laptopCd }
            ) {
                IsometricDevLaptop(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * 3D isometric developer laptop illustration resting on the bottom wave displaying </>.
 */
@Composable
private fun IsometricDevLaptop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient shadow beneath laptop
        drawOval(
            color = Color(0xFF3A0205).copy(alpha = 0.40f),
            topLeft = Offset(w * 0.08f, h * 0.72f),
            size = Size(w * 0.72f, h * 0.16f)
        )

        // Screen back outer bezel (tilted 3D perspective)
        val lidOuter = Path().apply {
            moveTo(w * 0.34f, h * 0.16f)
            lineTo(w * 0.76f, h * 0.10f)
            lineTo(w * 0.73f, h * 0.61f)
            lineTo(w * 0.31f, h * 0.66f)
            close()
        }
        drawPath(
            path = lidOuter,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF3DFE3), Color(0xFFCCAAB0)),
                start = Offset(w * 0.34f, h * 0.16f),
                end = Offset(w * 0.76f, h * 0.61f)
            )
        )

        // Dark glossy display panel
        val screenPanel = Path().apply {
            moveTo(w * 0.365f, h * 0.195f)
            lineTo(w * 0.735f, h * 0.14f)
            lineTo(w * 0.708f, h * 0.58f)
            lineTo(w * 0.335f, h * 0.628f)
            close()
        }
        drawPath(
            path = screenPanel,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF190609), Color(0xFF090204)),
                start = Offset(w * 0.36f, h * 0.19f),
                end = Offset(w * 0.71f, h * 0.58f)
            )
        )

        // Glowing crimson </> code emblem on laptop display
        val cx = w * 0.535f
        val cy = h * 0.385f
        val codeStroke = Stroke(width = w * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val leftBracket = Path().apply {
            moveTo(cx - w * 0.055f, cy - h * 0.065f)
            lineTo(cx - w * 0.105f, cy + h * 0.005f)
            lineTo(cx - w * 0.055f, cy + h * 0.075f)
        }
        val rightBracket = Path().apply {
            moveTo(cx + w * 0.055f, cy - h * 0.075f)
            lineTo(cx + w * 0.105f, cy - h * 0.01f)
            lineTo(cx + w * 0.055f, cy + h * 0.06f)
        }
        val slash = Path().apply {
            moveTo(cx + w * 0.022f, cy - h * 0.09f)
            lineTo(cx - w * 0.022f, cy + h * 0.085f)
        }
        val glowColor = Color(0xFFFF3B47).copy(alpha = 0.35f)
        val glowStroke = Stroke(width = w * 0.044f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(leftBracket, color = glowColor, style = glowStroke)
        drawPath(rightBracket, color = glowColor, style = glowStroke)
        drawPath(slash, color = glowColor, style = glowStroke)

        val emblemColor = Color(0xFFF42534)
        drawPath(leftBracket, color = emblemColor, style = codeStroke)
        drawPath(rightBracket, color = emblemColor, style = codeStroke)
        drawPath(slash, color = emblemColor, style = codeStroke)

        // Keyboard deck (isometric base)
        val deckTop = Path().apply {
            moveTo(w * 0.31f, h * 0.66f)
            lineTo(w * 0.73f, h * 0.61f)
            lineTo(w * 0.54f, h * 0.80f)
            lineTo(w * 0.12f, h * 0.77f)
            close()
        }
        drawPath(
            path = deckTop,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF6E7EA), Color(0xFFD8BDC2)),
                start = Offset(w * 0.15f, h * 0.77f),
                end = Offset(w * 0.70f, h * 0.62f)
            )
        )

        // Keyboard dark recessed bay
        val keyBay = Path().apply {
            moveTo(w * 0.32f, h * 0.675f)
            lineTo(w * 0.65f, h * 0.635f)
            lineTo(w * 0.55f, h * 0.735f)
            lineTo(w * 0.22f, h * 0.725f)
            close()
        }
        drawPath(path = keyBay, color = Color(0xFF421C22).copy(alpha = 0.75f))

        // Front lip thickness for 3D depth
        val frontLip = Path().apply {
            moveTo(w * 0.12f, h * 0.77f)
            lineTo(w * 0.54f, h * 0.80f)
            lineTo(w * 0.54f, h * 0.832f)
            lineTo(w * 0.12f, h * 0.798f)
            close()
        }
        drawPath(path = frontLip, color = Color(0xFFA8838B))
    }
}

@Composable
fun DevHubBrandHeader(modifier: Modifier = Modifier) {
    val logoCd = stringResource(R.string.cd_brand_logo)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 3D glossy dark rounded-square </> emblem matching reference screenshot
        Box(
            modifier = Modifier
                .size(76.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = DevHubPalette.CrimsonBright,
                    spotColor = DevHubPalette.CrimsonPrimary
                )
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DevHubPalette.LogoDarkTop,
                            DevHubPalette.LogoDarkBottom
                        )
                    )
                )
                .semantics { contentDescription = logoCd },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle top specular highlight & red rim
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            DevHubPalette.CrimsonBright.copy(alpha = 0.35f)
                        )
                    ),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                val cx = size.width / 2f
                val cy = size.height / 2f
                val s = size.width * 0.15f
                val stroke = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val glowStroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                val left = Path().apply {
                    moveTo(cx - s * 1.15f, cy - s * 0.9f)
                    lineTo(cx - s * 2.1f, cy)
                    lineTo(cx - s * 1.15f, cy + s * 0.9f)
                }
                val right = Path().apply {
                    moveTo(cx + s * 1.15f, cy - s * 0.9f)
                    lineTo(cx + s * 2.1f, cy)
                    lineTo(cx + s * 1.15f, cy + s * 0.9f)
                }
                val slash = Path().apply {
                    moveTo(cx + s * 0.42f, cy - s * 1.25f)
                    lineTo(cx - s * 0.42f, cy + s * 1.25f)
                }

                val glow = DevHubPalette.CrimsonBright.copy(alpha = 0.28f)
                drawPath(left, color = glow, style = glowStroke)
                drawPath(right, color = glow, style = glowStroke)
                drawPath(slash, color = glow, style = glowStroke)

                val fg = Color(0xFFE31B26)
                drawPath(left, color = fg, style = stroke)
                drawPath(right, color = fg, style = stroke)
                drawPath(slash, color = fg, style = stroke)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = DevHubPalette.InkPrimary)) {
                    append(stringResource(R.string.brand_dev))
                }
                withStyle(SpanStyle(color = DevHubPalette.CrimsonPrimary)) {
                    append(stringResource(R.string.brand_hub))
                }
            },
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 36.sp
            )
        )

        Text(
            text = stringResource(R.string.brand_tagline),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                color = DevHubPalette.InkPrimary.copy(alpha = 0.85f),
                fontSize = 13.5.sp
            )
        )
    }
}

@Composable
fun PhoneCircleBadge(modifier: Modifier = Modifier) {
    val cd = stringResource(R.string.cd_phone_badge)
    Box(
        modifier = modifier
            .size(44.dp)
            .shadow(4.dp, CircleShape, spotColor = DevHubPalette.CrimsonPrimary)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(DevHubPalette.CrimsonBright, DevHubPalette.CrimsonPrimary)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = LucideIcons.PhoneCall,
            contentDescription = cd,
            tint = Color.White,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
fun GoogleColorLogo(modifier: Modifier = Modifier) {
    val cd = stringResource(R.string.cd_google_logo)
    Canvas(
        modifier = modifier
            .size(22.dp)
            .semantics { contentDescription = cd }
    ) {
        val strokeW = size.width * 0.21f
        val pad = strokeW / 2f
        val arcSize = Size(size.width - strokeW, size.height - strokeW)
        val tl = Offset(pad, pad)

        // Red top arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -145f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 75f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 98f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Blue right arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )
        // Blue horizontal bar
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width * 0.96f, size.height * 0.50f),
            strokeWidth = strokeW,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun DevHubSecurityFooter(modifier: Modifier = Modifier) {
    val shieldCd = stringResource(R.string.cd_security_shield)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .semantics { contentDescription = shieldCd },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val shield = Path().apply {
                    moveTo(w * 0.5f, h * 0.06f)
                    lineTo(w * 0.90f, h * 0.22f)
                    cubicTo(w * 0.90f, h * 0.62f, w * 0.72f, h * 0.84f, w * 0.5f, h * 0.95f)
                    cubicTo(w * 0.28f, h * 0.84f, w * 0.10f, h * 0.62f, w * 0.10f, h * 0.22f)
                    close()
                }
                drawPath(
                    path = shield,
                    brush = Brush.verticalGradient(
                        colors = listOf(DevHubPalette.CrimsonBright, DevHubPalette.CrimsonDeep)
                    )
                )
                drawPath(
                    path = shield,
                    color = Color(0xFFFFD6D9).copy(alpha = 0.65f),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                val check = Path().apply {
                    moveTo(w * 0.33f, h * 0.50f)
                    lineTo(w * 0.46f, h * 0.63f)
                    lineTo(w * 0.69f, h * 0.38f)
                }
                drawPath(
                    path = check,
                    color = Color.White,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.security_footer),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = DevHubPalette.InkSecondary
            )
        )
    }
}
