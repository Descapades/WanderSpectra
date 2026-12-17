package com.wanderspectra.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

@Composable
fun rememberMapPin(pinColor: Color): BitmapDescriptor {
    return remember(pinColor) {
        val bitmap = Bitmap.createBitmap(
            72,
            96,
            Bitmap.Config.ARGB_8888
        )

        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pinColor.toArgb()
            style = Paint.Style.FILL
        }

        val path = Path().apply {
            moveTo(36f, 94f)
            cubicTo(28f, 78f, 4f, 57f, 4f, 36f)
            cubicTo(4f, -7f, 68f, -7f, 68f, 36f)
            cubicTo(68f, 57f, 44f, 78f, 36f, 94f)
            close()
        }

        canvas.drawPath(path, paint)

        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(36f, 34f, 10f, paint)

        BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}

