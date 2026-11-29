package com.quickshare.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quickshare.tv.protocol.DeviceType

@Composable
fun ReceiveTabIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.16f),
            end = Offset(w * 0.50f, h * 0.68f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
        val head = Path().apply {
            moveTo(w * 0.28f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.70f)
            lineTo(w * 0.72f, h * 0.48f)
        }
        drawPath(path = head, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.20f, h * 0.86f),
            end = Offset(w * 0.80f, h * 0.86f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SendTabIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.70f),
            end = Offset(w * 0.50f, h * 0.18f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
        val head = Path().apply {
            moveTo(w * 0.28f, h * 0.38f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.72f, h * 0.38f)
        }
        drawPath(path = head, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.20f, h * 0.86f),
            end = Offset(w * 0.80f, h * 0.86f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TvDeviceIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.20f),
            size = Size(w * 0.76f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.34f, h * 0.82f),
            end = Offset(w * 0.66f, h * 0.82f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun DeviceTypeIcon(
    deviceType: DeviceType,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    when (deviceType) {
        DeviceType.PHONE -> PhoneDeviceIcon(tint = tint, modifier = modifier, size = size)
        DeviceType.TABLET -> TabletDeviceIcon(tint = tint, modifier = modifier, size = size)
        DeviceType.COMPUTER_OR_TV -> TvDeviceIcon(tint = tint, modifier = modifier, size = size)
        DeviceType.UNKNOWN -> PhoneDeviceIcon(tint = tint, modifier = modifier, size = size)
    }
}

@Composable
fun PhoneDeviceIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.085f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.27f, h * 0.12f),
            size = Size(w * 0.46f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.77f),
            end = Offset(w * 0.57f, h * 0.77f),
            strokeWidth = sw * 0.85f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TabletDeviceIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.085f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.22f),
            size = Size(w * 0.76f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.22f, h * 0.24f),
            end = Offset(w * 0.22f, h * 0.76f),
            strokeWidth = sw * 0.75f
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.78f, h * 0.24f),
            end = Offset(w * 0.78f, h * 0.76f),
            strokeWidth = sw * 0.75f
        )
    }
}

@Composable
fun FileGlyphIcon(
    isApk: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        if (isApk) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.16f, h * 0.18f),
                size = Size(w * 0.68f, h * 0.64f),
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                style = stroke
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.50f, h * 0.34f),
                end = Offset(w * 0.50f, h * 0.66f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.36f, h * 0.53f),
                end = Offset(w * 0.50f, h * 0.67f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.64f, h * 0.53f),
                end = Offset(w * 0.50f, h * 0.67f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        } else {
            val doc = Path().apply {
                moveTo(w * 0.22f, h * 0.14f)
                lineTo(w * 0.58f, h * 0.14f)
                lineTo(w * 0.78f, h * 0.34f)
                lineTo(w * 0.78f, h * 0.86f)
                lineTo(w * 0.22f, h * 0.86f)
                close()
            }
            drawPath(path = doc, color = tint, style = stroke)
            val fold = Path().apply {
                moveTo(w * 0.56f, h * 0.15f)
                lineTo(w * 0.56f, h * 0.35f)
                lineTo(w * 0.76f, h * 0.35f)
            }
            drawPath(path = fold, color = tint, style = stroke)
        }
    }
}

@Composable
fun ScanWavesIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val center = Offset(w * 0.5f, h * 0.5f)

        drawCircle(color = tint, radius = w * 0.11f, center = center)
        drawCircle(
            color = tint.copy(alpha = 0.75f),
            radius = w * 0.26f,
            center = center,
            style = Stroke(width = sw)
        )
        drawCircle(
            color = tint.copy(alpha = 0.42f),
            radius = w * 0.42f,
            center = center,
            style = Stroke(width = sw)
        )
    }
}

@Composable
fun PlayTriangleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val triangle = Path().apply {
            moveTo(w * 0.15f, h * 0.08f)
            lineTo(w * 0.91f, h * 0.50f)
            lineTo(w * 0.15f, h * 0.92f)
            close()
        }
        drawPath(path = triangle, color = tint)
    }
}

@Composable
fun StopSquareIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.12f),
            size = Size(w * 0.76f, h * 0.76f)
        )
    }
}

@Composable
fun TrashIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Lid top line
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * 0.25f),
            end = Offset(w * 0.82f, h * 0.25f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        // Lid handle
        drawLine(
            color = tint,
            start = Offset(w * 0.38f, h * 0.14f),
            end = Offset(w * 0.62f, h * 0.14f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        // Bin body
        val bin = Path().apply {
            moveTo(w * 0.26f, h * 0.26f)
            lineTo(w * 0.31f, h * 0.86f)
            lineTo(w * 0.69f, h * 0.86f)
            lineTo(w * 0.74f, h * 0.26f)
        }
        drawPath(path = bin, color = tint, style = stroke)
        // Inner vertical ribs
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.42f),
            end = Offset(w * 0.44f, h * 0.72f),
            strokeWidth = sw * 0.85f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.57f, h * 0.42f),
            end = Offset(w * 0.56f, h * 0.72f),
            strokeWidth = sw * 0.85f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun FolderIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.24f)
            lineTo(w * 0.52f, h * 0.34f)
            lineTo(w * 0.86f, h * 0.34f)
            lineTo(w * 0.86f, h * 0.80f)
            lineTo(w * 0.14f, h * 0.80f)
            close()
        }
        drawPath(path = path, color = tint, style = stroke)
    }
}

@Composable
fun ChevronIcon(
    expanded: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            if (expanded) {
                moveTo(w * 0.22f, h * 0.62f)
                lineTo(w * 0.50f, h * 0.34f)
                lineTo(w * 0.78f, h * 0.62f)
            } else {
                moveTo(w * 0.22f, h * 0.38f)
                lineTo(w * 0.50f, h * 0.66f)
                lineTo(w * 0.78f, h * 0.38f)
            }
        }
        drawPath(path = path, color = tint, style = stroke)
    }
}

@Composable
fun AlertExclamationIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val triangle = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.84f)
            lineTo(w * 0.12f, h * 0.84f)
            close()
        }
        drawPath(path = triangle, color = tint, style = stroke)
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.40f),
            end = Offset(w * 0.50f, h * 0.60f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = tint,
            radius = sw * 0.65f,
            center = Offset(w * 0.50f, h * 0.73f)
        )
    }
}

@Composable
fun InfoCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawCircle(
            color = tint,
            radius = w * 0.41f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = sw)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.28f),
            end = Offset(w * 0.50f, h * 0.54f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = tint,
            radius = sw * 0.65f,
            center = Offset(w * 0.50f, h * 0.70f)
        )
    }
}

@Composable
fun CheckmarkIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 13.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.54f)
            lineTo(w * 0.40f, h * 0.78f)
            lineTo(w * 0.84f, h * 0.24f)
        }
        drawPath(path = path, color = tint, style = stroke)
    }
}

@Composable
fun BluetoothSymbolIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.74f, h * 0.70f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.74f, h * 0.30f)
            lineTo(w * 0.28f, h * 0.70f)
        }
        drawPath(path = path, color = tint, style = stroke)
    }
}
