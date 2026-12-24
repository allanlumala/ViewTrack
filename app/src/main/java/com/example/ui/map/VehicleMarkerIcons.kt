package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.example.domain.MovementState
import com.example.domain.VehicleSymbol
import java.util.concurrent.ConcurrentHashMap

object VehicleMarkerIcons {
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()

    fun getVehicleMarkerBitmap(
        context: Context,
        symbol: VehicleSymbol,
        movementState: MovementState,
        isSelected: Boolean,
        engineCut: Boolean
    ): Bitmap {
        val key = "${symbol.name}_${movementState.name}_${isSelected}_$engineCut"
        return bitmapCache.getOrPut(key) {
            val density = context.resources.displayMetrics.density
            val sizePx = (if (isSelected) 54f else 44f) * density
            val created = Bitmap.createBitmap(sizePx.toInt(), sizePx.toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(created)
            drawMarker(canvas, sizePx, symbol, movementState, isSelected, engineCut, density)
            created
        }
    }

    fun getVehicleMarkerDrawable(
        context: Context,
        symbol: VehicleSymbol,
        movementState: MovementState,
        isSelected: Boolean,
        engineCut: Boolean
    ): Drawable = BitmapDrawable(
        context.resources,
        getVehicleMarkerBitmap(context, symbol, movementState, isSelected, engineCut)
    )

    fun getPinBitmap(context: Context, fillColorHex: String): Bitmap {
        val key = "pin_$fillColorHex"
        return bitmapCache.getOrPut(key) {
            val density = context.resources.displayMetrics.density
            val size = (28f * density).toInt()
            val created = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(created)
            val cx = size / 2f
            val cy = size / 2f
            val r = size * 0.36f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(fillColorHex)
                style = Paint.Style.FILL
            }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 2.5f * density
            }
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, border)
            created
        }
    }

    fun getPinDrawable(context: Context, fillColorHex: String): Drawable =
        BitmapDrawable(context.resources, getPinBitmap(context, fillColorHex))

    private fun drawMarker(
        canvas: Canvas,
        size: Float,
        symbol: VehicleSymbol,
        state: MovementState,
        isSelected: Boolean,
        engineCut: Boolean,
        density: Float
    ) {
        val cx = size / 2f
        val cy = size / 2f
        val statusColor = when (state) {
            MovementState.MOVING -> Color.parseColor("#22C55E")
            MovementState.PARKED_UNDER_15M -> Color.parseColor("#FACC15")
            MovementState.PARKED_OVER_15M -> Color.parseColor("#EF4444")
        }

        val radius = size * 0.36f

        if (isSelected) {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(90, Color.red(statusColor), Color.green(statusColor), Color.blue(statusColor))
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, cy, size * 0.47f, haloPaint)
        }

        val chevronPath = Path().apply {
            moveTo(cx, cy - radius - 5.5f * density)
            lineTo(cx - 5f * density, cy - radius + 1.5f * density)
            lineTo(cx + 5f * density, cy - radius + 1.5f * density)
            close()
        }
        val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(chevronPath, chevronPaint)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D1724")
            style = Paint.Style.FILL
            setShadowLayer(3f * density, 0f, 1.5f * density, Color.argb(140, 0, 0, 0))
        }
        canvas.drawCircle(cx, cy, radius, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusColor
            style = Paint.Style.STROKE
            strokeWidth = (if (isSelected) 3.2f else 2.5f) * density
        }
        canvas.drawCircle(cx, cy, radius - 1f * density, ringPaint)

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D1724")
            style = Paint.Style.FILL
        }

        val s = radius * 0.65f
        when (symbol) {
            VehicleSymbol.CAR -> drawCarSilhouette(canvas, cx, cy, s, iconPaint, detailPaint)
            VehicleSymbol.MOTORCYCLE -> drawMotorcycleSilhouette(canvas, cx, cy, s, iconPaint, detailPaint, density)
            VehicleSymbol.MINIVAN -> drawMinivanSilhouette(canvas, cx, cy, s, iconPaint, detailPaint)
        }

        if (engineCut) {
            val badgeR = 5.5f * density
            val bx = cx + radius * 0.72f
            val by = cy + radius * 0.72f
            val cutBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EF4444")
                style = Paint.Style.FILL
            }
            val cutBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.2f * density
            }
            canvas.drawCircle(bx, by, badgeR, cutBg)
            canvas.drawCircle(bx, by, badgeR, cutBorder)
            val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = 1.5f * density
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(bx - 2.3f * density, by - 2.3f * density, bx + 2.3f * density, by + 2.3f * density, slashPaint)
        }
    }

    private fun drawCarSilhouette(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        bodyPaint: Paint,
        windowPaint: Paint
    ) {
        val body = RectF(cx - s * 0.56f, cy - s * 0.95f, cx + s * 0.56f, cy + s * 0.95f)
        canvas.drawRoundRect(body, s * 0.32f, s * 0.36f, bodyPaint)

        val windshield = Path().apply {
            moveTo(cx - s * 0.42f, cy - s * 0.18f)
            lineTo(cx - s * 0.34f, cy - s * 0.52f)
            lineTo(cx + s * 0.34f, cy - s * 0.52f)
            lineTo(cx + s * 0.42f, cy - s * 0.18f)
            close()
        }
        canvas.drawPath(windshield, windowPaint)

        val rearWindow = RectF(cx - s * 0.36f, cy + s * 0.36f, cx + s * 0.36f, cy + s * 0.62f)
        canvas.drawRoundRect(rearWindow, s * 0.1f, s * 0.1f, windowPaint)
    }

    private fun drawMotorcycleSilhouette(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        bodyPaint: Paint,
        detailPaint: Paint,
        density: Float
    ) {
        val frontTire = RectF(cx - s * 0.14f, cy - s * 1.0f, cx + s * 0.14f, cy - s * 0.5f)
        val rearTire = RectF(cx - s * 0.16f, cy + s * 0.48f, cx + s * 0.16f, cy + s * 1.0f)
        canvas.drawRoundRect(frontTire, s * 0.08f, s * 0.08f, bodyPaint)
        canvas.drawRoundRect(rearTire, s * 0.08f, s * 0.08f, bodyPaint)

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 2.6f * density
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - s * 0.62f, cy - s * 0.38f, cx + s * 0.62f, cy - s * 0.38f, barPaint)

        val tank = RectF(cx - s * 0.28f, cy - s * 0.48f, cx + s * 0.28f, cy + s * 0.56f)
        canvas.drawRoundRect(tank, s * 0.22f, s * 0.25f, bodyPaint)

        canvas.drawCircle(cx, cy - s * 0.05f, s * 0.2f, detailPaint)
        canvas.drawCircle(cx, cy - s * 0.05f, s * 0.13f, bodyPaint)
    }

    private fun drawMinivanSilhouette(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        s: Float,
        bodyPaint: Paint,
        windowPaint: Paint
    ) {
        val body = RectF(cx - s * 0.64f, cy - s * 1.0f, cx + s * 0.64f, cy + s * 1.0f)
        canvas.drawRoundRect(body, s * 0.22f, s * 0.24f, bodyPaint)

        val windshield = RectF(cx - s * 0.5f, cy - s * 0.72f, cx + s * 0.5f, cy - s * 0.38f)
        canvas.drawRoundRect(windshield, s * 0.1f, s * 0.1f, windowPaint)

        val railLeft = RectF(cx - s * 0.42f, cy - s * 0.22f, cx - s * 0.32f, cy + s * 0.68f)
        val railRight = RectF(cx + s * 0.32f, cy - s * 0.22f, cx + s * 0.42f, cy + s * 0.68f)
        canvas.drawRoundRect(railLeft, s * 0.05f, s * 0.05f, windowPaint)
        canvas.drawRoundRect(railRight, s * 0.05f, s * 0.05f, windowPaint)

        val rearGlass = RectF(cx - s * 0.46f, cy + s * 0.76f, cx + s * 0.46f, cy + s * 0.9f)
        canvas.drawRoundRect(rearGlass, s * 0.06f, s * 0.06f, windowPaint)
    }
}
