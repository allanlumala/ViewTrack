package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import com.example.model.MovementState
import com.example.model.VehicleSymbol

object VehicleMarkerBitmaps {
    private fun statusColorInt(state: MovementState): Int = when (state) {
        MovementState.MOVING -> Color.parseColor("#22C55E")
        MovementState.PARKED_UNDER_15M -> Color.parseColor("#FACC15")
        MovementState.PARKED_OVER_15M -> Color.parseColor("#EF4444")
    }

    fun buildVehicleMarkerDrawable(
        context: Context,
        symbol: VehicleSymbol,
        movementState: MovementState,
        isSelected: Boolean,
        engineCut: Boolean,
        course: Float
    ): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val sizeDp = if (isSelected) 54f else 44f
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx * 0.36f
        val statusColor = statusColorInt(movementState)
        val strokeWidth = (if (isSelected) 3.2f else 2.5f) * density
        val s = radius * 0.65f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        if (isSelected) {
            fillPaint.color = statusColor
            fillPaint.alpha = 90
            canvas.drawCircle(cx, cy, sizePx * 0.47f, fillPaint)
            fillPaint.alpha = 255
        }

        canvas.save()
        canvas.rotate(course, cx, cy)

        // Direction arrow triangle
        val arrowPath = Path().apply {
            moveTo(cx, cy - radius - 5.5f * density)
            lineTo(cx - 5f * density, cy - radius + 1.5f * density)
            lineTo(cx + 5f * density, cy - radius + 1.5f * density)
            close()
        }
        fillPaint.color = statusColor
        canvas.drawPath(arrowPath, fillPaint)

        // Dark background circle
        fillPaint.color = Color.parseColor("#0D1724")
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // Status ring
        strokePaint.color = statusColor
        strokePaint.strokeWidth = strokeWidth
        canvas.drawCircle(cx, cy, radius - density, strokePaint)

        // Vehicle silhouette
        val darkInk = Color.parseColor("#0D1724")
        when (symbol) {
            VehicleSymbol.CAR -> {
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(
                    RectF(cx - s * 0.56f, cy - s * 0.95f, cx + s * 0.56f, cy + s * 0.95f),
                    s * 0.34f,
                    s * 0.34f,
                    fillPaint
                )
                val windshield = Path().apply {
                    moveTo(cx - s * 0.42f, cy - s * 0.18f)
                    lineTo(cx - s * 0.34f, cy - s * 0.52f)
                    lineTo(cx + s * 0.34f, cy - s * 0.52f)
                    lineTo(cx + s * 0.42f, cy - s * 0.18f)
                    close()
                }
                fillPaint.color = darkInk
                canvas.drawPath(windshield, fillPaint)
                canvas.drawRoundRect(
                    RectF(cx - s * 0.36f, cy + s * 0.36f, cx + s * 0.36f, cy + s * 0.62f),
                    s * 0.1f,
                    s * 0.1f,
                    fillPaint
                )
            }

            VehicleSymbol.MOTORCYCLE -> {
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(
                    RectF(cx - s * 0.14f, cy - s * 1.0f, cx + s * 0.14f, cy - s * 0.50f),
                    s * 0.08f,
                    s * 0.08f,
                    fillPaint
                )
                canvas.drawRoundRect(
                    RectF(cx - s * 0.16f, cy + s * 0.48f, cx + s * 0.16f, cy + s * 1.0f),
                    s * 0.08f,
                    s * 0.08f,
                    fillPaint
                )
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = 2.6f * density
                strokePaint.strokeCap = Paint.Cap.ROUND
                canvas.drawLine(cx - s * 0.62f, cy - s * 0.38f, cx + s * 0.62f, cy - s * 0.38f, strokePaint)

                canvas.drawRoundRect(
                    RectF(cx - s * 0.28f, cy - s * 0.48f, cx + s * 0.28f, cy + s * 0.56f),
                    s * 0.24f,
                    s * 0.24f,
                    fillPaint
                )
                fillPaint.color = darkInk
                canvas.drawCircle(cx, cy - s * 0.05f, s * 0.2f, fillPaint)
                fillPaint.color = Color.WHITE
                canvas.drawCircle(cx, cy - s * 0.05f, s * 0.13f, fillPaint)
            }

            VehicleSymbol.MINIVAN -> {
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(
                    RectF(cx - s * 0.64f, cy - s * 1.0f, cx + s * 0.64f, cy + s * 1.0f),
                    s * 0.23f,
                    s * 0.23f,
                    fillPaint
                )
                fillPaint.color = darkInk
                canvas.drawRoundRect(
                    RectF(cx - s * 0.5f, cy - s * 0.72f, cx + s * 0.5f, cy - s * 0.38f),
                    s * 0.1f,
                    s * 0.1f,
                    fillPaint
                )
                canvas.drawRoundRect(
                    RectF(cx - s * 0.42f, cy - s * 0.22f, cx - s * 0.32f, cy + s * 0.68f),
                    s * 0.05f,
                    s * 0.05f,
                    fillPaint
                )
                canvas.drawRoundRect(
                    RectF(cx + s * 0.32f, cy - s * 0.22f, cx + s * 0.42f, cy + s * 0.68f),
                    s * 0.05f,
                    s * 0.05f,
                    fillPaint
                )
                canvas.drawRoundRect(
                    RectF(cx - s * 0.46f, cy + s * 0.76f, cx + s * 0.46f, cy + s * 0.90f),
                    s * 0.06f,
                    s * 0.06f,
                    fillPaint
                )
            }
        }

        canvas.restore()

        // Engine cut badge (unrotated bottom-right)
        if (engineCut) {
            val bx = cx + radius * 0.72f
            val by = cy + radius * 0.72f
            val badgeR = 5.5f * density
            fillPaint.color = Color.parseColor("#EF4444")
            canvas.drawCircle(bx, by, badgeR, fillPaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 1.2f * density
            canvas.drawCircle(bx, by, badgeR, strokePaint)
            strokePaint.strokeWidth = 1.5f * density
            strokePaint.strokeCap = Paint.Cap.ROUND
            val d = 2.3f * density
            canvas.drawLine(bx - d, by - d, bx + d, by + d, strokePaint)
        }

        return BitmapDrawable(context.resources, bitmap)
    }

    fun buildPinDrawable(context: Context, fillHex: String): BitmapDrawable {
        val density = context.resources.displayMetrics.density
        val sizePx = (24f * density).toInt().coerceAtLeast(24)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = sizePx / 2f
        val r = 8.5f * density

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor(fillHex)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2.5f * density
        }
        canvas.drawCircle(c, c, r, fillPaint)
        canvas.drawCircle(c, c, r, strokePaint)
        return BitmapDrawable(context.resources, bitmap)
    }
}
