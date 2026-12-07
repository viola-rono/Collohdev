package com.developersforrum.company.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Pure Lucide vector iconography (24x24 viewport, 2dp rounded strokes) matching reference design.
 */
object LucideIcons {

    private fun lucide(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private val stroke = SolidColor(Color.Black)

    val PhoneCall: ImageVector by lazy {
        lucide("lucide_phone_call") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(22f, 16.92f)
                verticalLineToRelative(3f)
                arcToRelative(2f, 2f, 0f, false, true, -2.18f, 2f)
                arcToRelative(19.79f, 19.79f, 0f, false, true, -8.63f, -3.07f)
                arcToRelative(19.5f, 19.5f, 0f, false, true, -6f, -6f)
                arcToRelative(19.79f, 19.79f, 0f, false, true, -3.07f, -8.67f)
                arcTo(2f, 2f, 0f, false, true, 4.11f, 2f)
                horizontalLineToRelative(3f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 1.72f)
                arcToRelative(12.84f, 12.84f, 0f, false, false, 0.7f, 2.81f)
                arcToRelative(2f, 2f, 0f, false, true, -0.45f, 2.11f)
                lineTo(8.09f, 9.91f)
                arcToRelative(16f, 16f, 0f, false, false, 6f, 6f)
                lineToRelative(1.27f, -1.27f)
                arcToRelative(2f, 2f, 0f, false, true, 2.11f, -0.45f)
                arcToRelative(12.84f, 12.84f, 0f, false, false, 2.81f, 0.7f)
                arcTo(2f, 2f, 0f, false, true, 22f, 16.92f)
                close()
                // Phone call waves
                moveTo(14.05f, 2f)
                arcTo(9f, 9f, 0f, false, true, 22f, 9.94f)
                moveTo(14.05f, 6f)
                arcTo(5f, 5f, 0f, false, true, 18f, 9.94f)
            }
        }
    }

    val Send: ImageVector by lazy {
        lucide("lucide_send") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.536f, 21.686f)
                arcToRelative(0.5f, 0.5f, 0f, false, false, 0.937f, -0.024f)
                lineToRelative(6.5f, -19f)
                arcToRelative(0.496f, 0.496f, 0f, false, false, -0.635f, -0.635f)
                lineToRelative(-19f, 6.5f)
                arcToRelative(0.5f, 0.5f, 0f, false, false, -0.024f, 0.937f)
                lineToRelative(7.93f, 3.18f)
                arcToRelative(2f, 2f, 0f, false, true, 1.112f, 1.11f)
                close()
                moveTo(21.854f, 2.147f)
                lineToRelative(-10.94f, 10.939f)
            }
        }
    }

    val Check: ImageVector by lazy {
        lucide("lucide_check") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 6f)
                lineTo(9f, 17f)
                lineToRelative(-5f, -5f)
            }
        }
    }

    val RotateCw: ImageVector by lazy {
        lucide("lucide_rotate_cw") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcToRelative(9f, 9f, 0f, true, true, -9f, -9f)
                curveToRelative(2.52f, 0f, 4.93f, 1f, 6.74f, 2.74f)
                lineTo(21f, 8f)
                moveTo(21f, 3f)
                verticalLineToRelative(5f)
                horizontalLineToRelative(-5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        lucide("lucide_chevron_down") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f)
                lineToRelative(6f, 6f)
                lineToRelative(6f, -6f)
            }
        }
    }

    val Search: ImageVector by lazy {
        lucide("lucide_search") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, -14f)
                close()
                moveTo(21f, 21f)
                lineToRelative(-4.3f, -4.3f)
            }
        }
    }

    val X: ImageVector by lazy {
        lucide("lucide_x") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 6f)
                lineTo(6f, 18f)
                moveTo(6f, 6f)
                lineToRelative(12f, 12f)
            }
        }
    }

    val WifiOff: ImageVector by lazy {
        lucide("lucide_wifi_off") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20f)
                horizontalLineToRelative(0.01f)
                moveTo(8.5f, 16.429f)
                arcToRelative(5f, 5f, 0f, false, true, 7f, 0f)
                moveTo(5f, 12.859f)
                arcToRelative(10f, 10f, 0f, false, true, 5.17f, -2.69f)
                moveTo(19f, 12.859f)
                arcToRelative(10f, 10f, 0f, false, false, -2.007f, -1.523f)
                moveTo(2f, 8.82f)
                arcToRelative(15f, 15f, 0f, false, true, 4.177f, -2.643f)
                moveTo(22f, 8.82f)
                arcToRelative(15f, 15f, 0f, false, false, -11.288f, -3.764f)
                moveTo(2f, 2f)
                lineToRelative(20f, 20f)
            }
        }
    }

    val ShieldCheck: ImageVector by lazy {
        lucide("lucide_shield_check") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 13f)
                curveToRelative(0f, 5f, -3.5f, 7.5f, -7.66f, 8.95f)
                arcToRelative(1f, 1f, 0f, false, true, -0.67f, -0.01f)
                curveTo(7.5f, 20.5f, 4f, 18f, 4f, 13f)
                verticalLineTo(6f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                curveToRelative(2f, 0f, 4.5f, -1.2f, 6.24f, -2.72f)
                arcToRelative(1.17f, 1.17f, 0f, false, true, 1.52f, 0f)
                curveTo(14.51f, 3.81f, 17f, 5f, 19f, 5f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                close()
                moveTo(9f, 12f)
                lineToRelative(2f, 2f)
                lineToRelative(4f, -4f)
            }
        }
    }

    val Smartphone: ImageVector by lazy {
        lucide("lucide_smartphone") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 2f)
                horizontalLineToRelative(10f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(16f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(7f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(4f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
                moveTo(12f, 18f)
                horizontalLineToRelative(0.01f)
            }
        }
    }

    val LogOut: ImageVector by lazy {
        lucide("lucide_log_out") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 21f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(4f)
                moveTo(16f, 17f)
                lineToRelative(5f, -5f)
                lineToRelative(-5f, -5f)
                moveTo(21f, 12f)
                horizontalLineTo(9f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        lucide("lucide_bell") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 8f)
                arcToRelative(6f, 6f, 0f, false, true, 12f, 0f)
                curveToRelative(0f, 7f, 3f, 9f, 3f, 9f)
                horizontalLineTo(3f)
                reflectiveCurveToRelative(3f, -2f, 3f, -9f)
                moveTo(10.3f, 21f)
                arcToRelative(1.94f, 1.94f, 0f, false, false, 3.4f, 0f)
            }
        }
    }

    val Clapperboard: ImageVector by lazy {
        lucide("lucide_clapperboard") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.2f, 6f)
                lineTo(3f, 11f)
                lineToRelative(-0.9f, -2.4f)
                curveToRelative(-0.3f, -1.1f, 0.3f, -2.2f, 1.3f, -2.5f)
                lineToRelative(13.5f, -4f)
                curveToRelative(1.1f, -0.3f, 2.2f, 0.3f, 2.5f, 1.3f)
                close()
                moveTo(6.2f, 5.3f)
                lineTo(9.3f, 8.9f)
                moveTo(12.4f, 3.4f)
                lineTo(15.5f, 7f)
                moveTo(3f, 11f)
                horizontalLineToRelative(18f)
                verticalLineToRelative(8f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                close()
                moveTo(10.5f, 14f)
                lineTo(15f, 16.3f)
                lineTo(10.5f, 18.6f)
                close()
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lucide("lucide_chevron_right") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 18f)
                lineToRelative(6f, -6f)
                lineToRelative(-6f, -6f)
            }
        }
    }

    val Home: ImageVector by lazy {
        lucide("lucide_home") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 21f)
                verticalLineToRelative(-8f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, -1f)
                horizontalLineToRelative(-4f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, 1f)
                verticalLineToRelative(8f)
                moveTo(3f, 10f)
                arcToRelative(2f, 2f, 0f, false, true, 0.709f, -1.528f)
                lineToRelative(7f, -5.999f)
                arcToRelative(2f, 2f, 0f, false, true, 2.582f, 0f)
                lineToRelative(7f, 5.999f)
                arcTo(2f, 2f, 0f, false, true, 21f, 10f)
                verticalLineToRelative(9f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                close()
            }
        }
    }

    val HomeFilled: ImageVector by lazy {
        lucide("lucide_home_filled") {
            path(fill = stroke) {
                moveTo(10.7f, 2.47f)
                arcToRelative(2f, 2f, 0f, false, true, 2.6f, 0f)
                lineToRelative(7f, 6f)
                arcTo(2f, 2f, 0f, false, true, 21f, 10f)
                verticalLineToRelative(9f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineToRelative(-3.5f)
                arcToRelative(0.5f, 0.5f, 0f, false, true, -0.5f, -0.5f)
                verticalLineTo(14f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, -1f)
                horizontalLineToRelative(-4f)
                arcToRelative(1f, 1f, 0f, false, false, -1f, 1f)
                verticalLineToRelative(6.5f)
                arcToRelative(0.5f, 0.5f, 0f, false, true, -0.5f, 0.5f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineToRelative(-9f)
                arcToRelative(2f, 2f, 0f, false, true, 0.7f, -1.53f)
                close()
            }
        }
    }

    val Users: ImageVector by lazy {
        lucide("lucide_users") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 21f)
                verticalLineToRelative(-2f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
                horizontalLineTo(6f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
                verticalLineToRelative(2f)
                moveTo(9f, 3f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(22f, 21f)
                verticalLineToRelative(-2f)
                arcToRelative(4f, 4f, 0f, false, false, -3f, -3.87f)
                moveTo(16f, 3.13f)
                arcToRelative(4f, 4f, 0f, false, true, 0f, 7.75f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        lucide("lucide_plus") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12f)
                horizontalLineToRelative(14f)
                moveTo(12f, 5f)
                verticalLineToRelative(14f)
            }
        }
    }

    val MessageCircle: ImageVector by lazy {
        lucide("lucide_message_circle") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7.9f, 20f)
                arcTo(9f, 9f, 0f, true, false, 4f, 16.1f)
                lineTo(2f, 22f)
                close()
                moveTo(8f, 12f)
                horizontalLineToRelative(0.01f)
                moveTo(12f, 12f)
                horizontalLineToRelative(0.01f)
                moveTo(16f, 12f)
                horizontalLineToRelative(0.01f)
            }
        }
    }

    val User: ImageVector by lazy {
        lucide("lucide_user") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 21f)
                verticalLineToRelative(-2f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
                horizontalLineTo(9f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
                verticalLineToRelative(2f)
                moveTo(12f, 3f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
            }
        }
    }

    val Clock: ImageVector by lazy {
        lucide("lucide_clock") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(12f, 6f)
                verticalLineToRelative(6f)
                lineToRelative(4f, 2f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        lucide("lucide_camera") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.5f, 4f)
                horizontalLineToRelative(-5f)
                lineTo(7f, 7f)
                horizontalLineTo(4f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
                verticalLineToRelative(9f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
                horizontalLineToRelative(16f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
                verticalLineTo(9f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, -2f)
                horizontalLineToRelative(-3f)
                close()
                moveTo(12f, 10f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
            }
        }
    }

    val Pencil: ImageVector by lazy {
        lucide("lucide_pencil") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21.174f, 6.812f)
                arcToRelative(1f, 1f, 0f, false, false, -3.986f, -3.987f)
                lineTo(3.842f, 16.174f)
                arcToRelative(2f, 2f, 0f, false, false, -0.5f, 0.83f)
                lineToRelative(-1.321f, 4.352f)
                arcToRelative(0.5f, 0.5f, 0f, false, false, 0.623f, 0.622f)
                lineToRelative(4.353f, -1.32f)
                arcToRelative(2f, 2f, 0f, false, false, 0.83f, -0.497f)
                close()
                moveTo(15f, 5f)
                lineToRelative(4f, 4f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        lucide("lucide_settings") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 9f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(19.4f, 15f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 0.33f, 1.82f)
                lineToRelative(0.06f, 0.06f)
                arcToRelative(2f, 2f, 0f, false, true, -2.83f, 2.83f)
                lineToRelative(-0.06f, -0.06f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1.82f, -0.33f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1f, 1.51f)
                verticalLineTo(21f)
                arcToRelative(2f, 2f, 0f, false, true, -4f, 0f)
                verticalLineToRelative(-0.09f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1.08f, -1.51f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1.82f, 0.33f)
                lineToRelative(-0.06f, 0.06f)
                arcToRelative(2f, 2f, 0f, false, true, -2.83f, -2.83f)
                lineToRelative(0.06f, -0.06f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 0.33f, -1.82f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1.51f, -1f)
                horizontalLineTo(3f)
                arcToRelative(2f, 2f, 0f, false, true, 0f, -4f)
                horizontalLineToRelative(0.09f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1.51f, -1.08f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -0.33f, -1.82f)
                lineToRelative(-0.06f, -0.06f)
                arcToRelative(2f, 2f, 0f, false, true, 2.83f, -2.83f)
                lineToRelative(0.06f, 0.06f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1.82f, 0.33f)
                horizontalLineTo(9f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1f, -1.51f)
                verticalLineTo(3f)
                arcToRelative(2f, 2f, 0f, false, true, 4f, 0f)
                verticalLineToRelative(0.09f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1f, 1.51f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1.82f, -0.33f)
                lineToRelative(0.06f, -0.06f)
                arcToRelative(2f, 2f, 0f, false, true, 2.83f, 2.83f)
                lineToRelative(-0.06f, 0.06f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -0.33f, 1.82f)
                verticalLineTo(9f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, 1.51f, 1f)
                horizontalLineTo(21f)
                arcToRelative(2f, 2f, 0f, false, true, 0f, 4f)
                horizontalLineToRelative(-0.09f)
                arcToRelative(1.65f, 1.65f, 0f, false, false, -1.51f, 1f)
                close()
            }
        }
    }

    val Share2: ImageVector by lazy {
        lucide("lucide_share_2") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 2f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(6f, 9f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(18f, 16f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(8.59f, 13.51f)
                lineToRelative(6.83f, 3.98f)
                moveTo(15.41f, 6.51f)
                lineToRelative(-6.82f, 3.98f)
            }
        }
    }

    val LayoutGrid: ImageVector by lazy {
        lucide("lucide_layout_grid") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 3f)
                horizontalLineToRelative(7f)
                verticalLineToRelative(7f)
                horizontalLineTo(3f)
                close()
                moveTo(14f, 3f)
                horizontalLineToRelative(7f)
                verticalLineToRelative(7f)
                horizontalLineToRelative(-7f)
                close()
                moveTo(14f, 14f)
                horizontalLineToRelative(7f)
                verticalLineToRelative(7f)
                horizontalLineToRelative(-7f)
                close()
                moveTo(3f, 14f)
                horizontalLineToRelative(7f)
                verticalLineToRelative(7f)
                horizontalLineTo(3f)
                close()
            }
        }
    }

    val Repeat2: ImageVector by lazy {
        lucide("lucide_repeat_2") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2f, 9f)
                lineToRelative(3f, -3f)
                lineToRelative(3f, 3f)
                moveTo(13f, 18f)
                horizontalLineTo(7f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(6f)
                moveTo(22f, 15f)
                lineToRelative(-3f, 3f)
                lineToRelative(-3f, -3f)
                moveTo(11f, 6f)
                horizontalLineToRelative(6f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(10f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        lucide("lucide_lock") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 11f)
                horizontalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(7f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineToRelative(-7f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
                moveTo(7f, 11f)
                verticalLineTo(7f)
                arcToRelative(5f, 5f, 0f, false, true, 10f, 0f)
                verticalLineToRelative(4f)
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        lucide("lucide_bookmark") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 21f)
                lineToRelative(-7f, -4f)
                lineToRelative(-7f, 4f)
                verticalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(10f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                close()
            }
        }
    }

    val Calendar: ImageVector by lazy {
        lucide("lucide_calendar") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 2f)
                verticalLineToRelative(4f)
                moveTo(16f, 2f)
                verticalLineToRelative(4f)
                moveTo(3f, 10f)
                horizontalLineToRelative(18f)
                moveTo(5f, 4f)
                horizontalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(6f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
            }
        }
    }

    val Copy: ImageVector by lazy {
        lucide("lucide_copy") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 8f)
                horizontalLineToRelative(10f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(10f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(10f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(10f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
                moveTo(4f, 16f)
                curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
                verticalLineTo(4f)
                curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
                horizontalLineToRelative(10f)
                curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            }
        }
    }

    val ArrowLeft: ImageVector by lazy {
        lucide("lucide_arrow_left") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(12f, 19f)
                lineToRelative(-7f, -7f)
                lineToRelative(7f, -7f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        lucide("lucide_moon") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcToRelative(6f, 6f, 0f, false, false, 9f, 9f)
                arcToRelative(9f, 9f, 0f, true, true, -9f, -9f)
                close()
            }
        }
    }

    val Sun: ImageVector by lazy {
        lucide("lucide_sun") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(12f, 2f)
                verticalLineToRelative(2f)
                moveTo(12f, 20f)
                verticalLineToRelative(2f)
                moveTo(4.93f, 4.93f)
                lineToRelative(1.41f, 1.41f)
                moveTo(17.66f, 17.66f)
                lineToRelative(1.41f, 1.41f)
                moveTo(2f, 12f)
                horizontalLineToRelative(2f)
                moveTo(20f, 12f)
                horizontalLineToRelative(2f)
                moveTo(6.34f, 17.66f)
                lineToRelative(-1.41f, 1.41f)
                moveTo(19.07f, 4.93f)
                lineToRelative(-1.41f, 1.41f)
            }
        }
    }

    val ShieldLock: ImageVector by lazy {
        lucide("lucide_shield_lock") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 13f)
                curveToRelative(0f, 5f, -3.5f, 7.5f, -7.66f, 8.95f)
                arcToRelative(1f, 1f, 0f, false, true, -0.67f, -0.01f)
                curveTo(7.5f, 20.5f, 4f, 18f, 4f, 13f)
                verticalLineTo(6f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                curveToRelative(2f, 0f, 4.5f, -1.2f, 6.24f, -2.72f)
                arcToRelative(1.17f, 1.17f, 0f, false, true, 1.52f, 0f)
                curveTo(14.51f, 3.81f, 17f, 5f, 19f, 5f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                close()
                moveTo(9f, 12f)
                horizontalLineToRelative(6f)
                verticalLineToRelative(4f)
                horizontalLineTo(9f)
                close()
                moveTo(10.5f, 12f)
                verticalLineToRelative(-1.5f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 3f, 0f)
                verticalLineTo(12f)
            }
        }
    }

    val Palette: ImageVector by lazy {
        lucide("lucide_palette") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.5f, 6.5f)
                horizontalLineToRelative(0.01f)
                moveTo(17.5f, 10.5f)
                horizontalLineToRelative(0.01f)
                moveTo(8.5f, 7.5f)
                horizontalLineToRelative(0.01f)
                moveTo(6.5f, 12.5f)
                horizontalLineToRelative(0.01f)
                moveTo(12f, 2f)
                curveTo(6.5f, 2f, 2f, 6.5f, 2f, 12f)
                reflectiveCurveToRelative(4.5f, 10f, 10f, 10f)
                curveToRelative(0.926f, 0f, 1.648f, -0.746f, 1.648f, -1.688f)
                curveToRelative(0f, -0.437f, -0.18f, -0.835f, -0.437f, -1.125f)
                curveToRelative(-0.29f, -0.289f, -0.438f, -0.652f, -0.438f, -1.125f)
                arcToRelative(1.64f, 1.64f, 0f, false, true, 1.668f, -1.668f)
                horizontalLineToRelative(1.996f)
                curveToRelative(3.051f, 0f, 5.555f, -2.503f, 5.555f, -5.554f)
                curveTo(21.965f, 6.012f, 17.461f, 2f, 12f, 2f)
                close()
            }
        }
    }

    val Database: ImageVector by lazy {
        lucide("lucide_database") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 5f)
                arcToRelative(9f, 3f, 0f, true, false, 18f, 0f)
                arcToRelative(9f, 3f, 0f, true, false, -18f, 0f)
                close()
                moveTo(3f, 5f)
                verticalLineTo(19f)
                arcTo(9f, 3f, 0f, false, false, 21f, 19f)
                verticalLineTo(5f)
                moveTo(3f, 12f)
                arcTo(9f, 3f, 0f, false, false, 21f, 12f)
            }
        }
    }

    val Play: ImageVector by lazy {
        lucide("lucide_play") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                lineToRelative(14f, 8f)
                lineToRelative(-14f, 8f)
                close()
            }
        }
    }

    val Download: ImageVector by lazy {
        lucide("lucide_download") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 15f)
                verticalLineToRelative(4f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineToRelative(-4f)
                moveTo(7f, 10f)
                lineToRelative(5f, 5f)
                lineToRelative(5f, -5f)
                moveTo(12f, 15f)
                verticalLineTo(3f)
            }
        }
    }

    val QrCode: ImageVector by lazy {
        lucide("lucide_qr_code") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 3f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(5f)
                horizontalLineTo(3f)
                close()
                moveTo(16f, 3f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(5f)
                horizontalLineToRelative(-5f)
                close()
                moveTo(3f, 16f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(5f)
                horizontalLineTo(3f)
                close()
                moveTo(12f, 3f)
                verticalLineToRelative(5f)
                moveTo(3f, 12f)
                horizontalLineToRelative(8f)
                moveTo(15f, 12f)
                horizontalLineToRelative(2f)
                moveTo(21f, 12f)
                verticalLineToRelative(4f)
                moveTo(12f, 16f)
                verticalLineToRelative(5f)
                moveTo(16f, 16f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(5f)
                moveTo(16f, 21f)
                horizontalLineToRelative(1f)
            }
        }
    }

    val Ban: ImageVector by lazy {
        lucide("lucide_ban") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(4.93f, 4.93f)
                lineToRelative(14.14f, 14.14f)
            }
        }
    }

    val FileText: ImageVector by lazy {
        lucide("lucide_file_text") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 2f)
                horizontalLineTo(6f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
                verticalLineToRelative(16f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
                horizontalLineToRelative(12f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
                verticalLineTo(7f)
                close()
                moveTo(14f, 2f)
                verticalLineToRelative(4f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
                horizontalLineToRelative(4f)
                moveTo(10f, 9f)
                horizontalLineTo(8f)
                moveTo(16f, 13f)
                horizontalLineTo(8f)
                moveTo(16f, 17f)
                horizontalLineTo(8f)
            }
        }
    }

    val LifeBuoy: ImageVector by lazy {
        lucide("lucide_life_buoy") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(12f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(4.93f, 4.93f)
                lineToRelative(4.24f, 4.24f)
                moveTo(14.83f, 9.17f)
                lineToRelative(4.24f, -4.24f)
                moveTo(14.83f, 14.83f)
                lineToRelative(4.24f, 4.24f)
                moveTo(9.17f, 14.83f)
                lineToRelative(-4.24f, 4.24f)
            }
        }
    }

    val Trash2: ImageVector by lazy {
        lucide("lucide_trash_2") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                horizontalLineToRelative(18f)
                moveTo(19f, 6f)
                verticalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(7f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(6f)
                moveTo(8f, 6f)
                verticalLineTo(4f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(4f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(2f)
                moveTo(10f, 11f)
                verticalLineToRelative(6f)
                moveTo(14f, 11f)
                verticalLineToRelative(6f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        lucide("lucide_wifi") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20f)
                horizontalLineToRelative(0.01f)
                moveTo(2f, 8.82f)
                arcToRelative(15f, 15f, 0f, false, true, 20f, 0f)
                moveTo(5f, 12.859f)
                arcToRelative(10f, 10f, 0f, false, true, 14f, 0f)
                moveTo(8.5f, 16.429f)
                arcToRelative(5f, 5f, 0f, false, true, 7f, 0f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        lucide("lucide_external_link") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 3f)
                horizontalLineToRelative(6f)
                verticalLineToRelative(6f)
                moveTo(10f, 14f)
                lineTo(21f, 3f)
                moveTo(18f, 13f)
                verticalLineToRelative(6f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(8f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(6f)
            }
        }
    }

    val Star: ImageVector by lazy {
        lucide("lucide_star") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                lineTo(15.09f, 8.26f)
                lineTo(22f, 9.27f)
                lineTo(17f, 14.14f)
                lineTo(18.18f, 21.02f)
                lineTo(12f, 17.77f)
                lineTo(5.82f, 21.02f)
                lineTo(7f, 14.14f)
                lineTo(2f, 9.27f)
                lineTo(8.91f, 8.26f)
                close()
            }
        }
    }

    val UserPlus: ImageVector by lazy {
        lucide("lucide_user_plus") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 21f)
                verticalLineToRelative(-2f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
                horizontalLineTo(6f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
                verticalLineToRelative(2f)
                moveTo(9f, 3f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(19f, 8f)
                verticalLineToRelative(6f)
                moveTo(22f, 11f)
                horizontalLineToRelative(-6f)
            }
        }
    }

    val UserCheck: ImageVector by lazy {
        lucide("lucide_user_check") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 21f)
                verticalLineToRelative(-2f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
                horizontalLineTo(6f)
                arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
                verticalLineToRelative(2f)
                moveTo(9f, 3f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(16f, 11f)
                lineToRelative(2f, 2f)
                lineToRelative(4f, -4f)
            }
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        lucide("lucide_sliders_horizontal") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 4f)
                horizontalLineToRelative(-7f)
                moveTo(10f, 4f)
                horizontalLineTo(3f)
                moveTo(21f, 12f)
                horizontalLineToRelative(-9f)
                moveTo(8f, 12f)
                horizontalLineTo(3f)
                moveTo(21f, 20f)
                horizontalLineToRelative(-5f)
                moveTo(12f, 20f)
                horizontalLineTo(3f)
                moveTo(14f, 2f)
                verticalLineToRelative(4f)
                moveTo(8f, 10f)
                verticalLineToRelative(4f)
                moveTo(16f, 18f)
                verticalLineToRelative(4f)
            }
        }
    }

    val RefreshCw: ImageVector by lazy {
        lucide("lucide_refresh_cw") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                arcToRelative(9f, 9f, 0f, false, true, 15.36f, -6.36f)
                lineTo(21f, 8f)
                moveTo(21f, 3f)
                verticalLineToRelative(5f)
                horizontalLineToRelative(-5f)
                moveTo(21f, 12f)
                arcToRelative(9f, 9f, 0f, false, true, -15.36f, 6.36f)
                lineTo(3f, 16f)
                moveTo(8f, 16f)
                horizontalLineTo(3f)
                verticalLineToRelative(5f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        lucide("lucide_chevron_left") {
            path(
                stroke = stroke,
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 18f)
                lineToRelative(-6f, -6f)
                lineToRelative(6f, -6f)
            }
        }
    }

    val MoreVertical: ImageVector by lazy {
        lucide("lucide_more_vertical") {
            path(fill = stroke) {
                moveTo(12f, 4f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(12f, 10.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(12f, 17f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
            }
        }
    }

    val Crown: ImageVector by lazy {
        lucide("lucide_crown") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11.562f, 3.266f)
                arcToRelative(0.5f, 0.5f, 0f, false, true, 0.876f, 0f)
                lineTo(15.39f, 8.87f)
                arcToRelative(1f, 1f, 0f, false, false, 1.516f, 0.294f)
                lineTo(21.183f, 5.5f)
                arcToRelative(0.5f, 0.5f, 0f, false, true, 0.798f, 0.519f)
                lineToRelative(-2.834f, 10.246f)
                arcToRelative(1f, 1f, 0f, false, true, -0.956f, 0.734f)
                horizontalLineTo(5.81f)
                arcToRelative(1f, 1f, 0f, false, true, -0.957f, -0.734f)
                lineTo(2.02f, 6.02f)
                arcToRelative(0.5f, 0.5f, 0f, false, true, 0.798f, -0.519f)
                lineToRelative(4.276f, 3.664f)
                arcToRelative(1f, 1f, 0f, false, false, 1.516f, -0.294f)
                close()
                moveTo(5f, 21f)
                horizontalLineToRelative(14f)
            }
        }
    }

    val Flag: ImageVector by lazy {
        lucide("lucide_flag") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 15f)
                reflectiveCurveToRelative(1f, -1f, 4f, -1f)
                reflectiveCurveToRelative(5f, 2f, 8f, 2f)
                reflectiveCurveToRelative(4f, -1f, 4f, -1f)
                verticalLineTo(3f)
                reflectiveCurveToRelative(-1f, 1f, -4f, 1f)
                reflectiveCurveToRelative(-5f, -2f, -8f, -2f)
                reflectiveCurveToRelative(-4f, 1f, -4f, 1f)
                close()
                moveTo(4f, 22f)
                verticalLineToRelative(-7f)
            }
        }
    }

    val Tag: ImageVector by lazy {
        lucide("lucide_tag") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12.586f, 2.586f)
                arcTo(2f, 2f, 0f, false, false, 11.172f, 2f)
                horizontalLineTo(4f)
                arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
                verticalLineToRelative(7.172f)
                arcToRelative(2f, 2f, 0f, false, false, 0.586f, 1.414f)
                lineToRelative(8.704f, 8.704f)
                arcToRelative(2.426f, 2.426f, 0f, false, false, 3.42f, 0f)
                lineToRelative(6.58f, -6.58f)
                arcToRelative(2.426f, 2.426f, 0f, false, false, 0f, -3.42f)
                close()
                moveTo(7.5f, 7.5f)
                horizontalLineToRelative(0.01f)
            }
        }
    }

    val Film: ImageVector by lazy {
        lucide("lucide_film") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 3f)
                horizontalLineToRelative(16f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(4f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
                moveTo(10f, 9f)
                lineToRelative(5f, 3f)
                lineToRelative(-5f, 3f)
                close()
            }
        }
    }

    val Heart: ImageVector by lazy {
        lucide("lucide_heart") {
            path(fill = stroke) {
                moveTo(19f, 14f)
                curveToRelative(1.49f, -1.46f, 3f, -3.21f, 3f, -5.5f)
                arcTo(5.5f, 5.5f, 0f, false, false, 16.5f, 3f)
                curveToRelative(-1.76f, 0f, -3f, 0.5f, -4.5f, 2f)
                curveToRelative(-1.5f, -1.5f, -2.74f, -2f, -4.5f, -2f)
                arcTo(5.5f, 5.5f, 0f, false, false, 2f, 8.5f)
                curveToRelative(0f, 2.3f, 1.5f, 4.05f, 3f, 5.5f)
                lineToRelative(7f, 7f)
                close()
            }
        }
    }

    val Globe: ImageVector by lazy {
        lucide("lucide_globe") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(12f, 2f)
                arcToRelative(14.5f, 14.5f, 0f, false, false, 0f, 20f)
                arcToRelative(14.5f, 14.5f, 0f, false, false, 0f, -20f)
                moveTo(2f, 12f)
                horizontalLineToRelative(20f)
            }
        }
    }

    val ImageIcon: ImageVector by lazy {
        lucide("lucide_image") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 3f)
                horizontalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(14f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                close()
                moveTo(9f, 7.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(21f, 15f)
                lineToRelative(-3.086f, -3.086f)
                arcToRelative(2f, 2f, 0f, false, false, -2.828f, 0f)
                lineTo(6f, 21f)
            }
        }
    }

    val PlayCircle: ImageVector by lazy {
        lucide("lucide_play_circle") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
                arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
                close()
                moveTo(10f, 8f)
                lineToRelative(6f, 4f)
                lineToRelative(-6f, 4f)
                close()
            }
        }
    }

    val Scissors: ImageVector by lazy {
        lucide("lucide_scissors") {
            path(
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 3f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(8.12f, 8.12f)
                lineTo(12f, 12f)
                moveTo(20f, 4f)
                lineTo(8.12f, 15.88f)
                moveTo(6f, 15f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                close()
                moveTo(14.8f, 14.8f)
                lineTo(20f, 20f)
            }
        }
    }

    val MoreHorizontal: ImageVector by lazy {
        lucide("lucide_more_horizontal") {
            path(fill = stroke) {
                moveTo(5f, 10.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(12f, 10.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(19f, 10.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
            }
        }
    }
}
