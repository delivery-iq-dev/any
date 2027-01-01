package com.vybe.audio.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ArtworkColorExtractor {
    suspend fun extractDominantColor(context: Context, artworkUri: String?): Color? =
        withContext(Dispatchers.IO) {
            if (artworkUri.isNullOrBlank()) return@withContext null
            runCatching {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(128)
                    .allowHardware(false)
                    .build()
                val result = (loader.execute(request) as? SuccessResult)?.drawable
                val bitmap: Bitmap = (result as? BitmapDrawable)?.bitmap ?: return@runCatching null
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                val rgb = palette.getDarkVibrantColor(
                    palette.getMutedColor(
                        palette.getDominantColor(0xFF1A1A1A.toInt())
                    )
                )
                Color(rgb)
            }.getOrNull()
        }
}
