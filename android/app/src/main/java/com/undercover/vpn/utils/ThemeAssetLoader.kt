package com.undercover.vpn.utils

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import java.io.File

object ThemeAssetLoader {
    private const val ASSETS_DIR = "theme_assets"
    private const val MAX_IMAGE_DIMENSION = 1920

    private fun assetsDir(context: Context): File =
        File(context.filesDir, ASSETS_DIR).apply { mkdirs() }

    fun importFont(context: Context, uri: Uri): String? = runCatching {
        val ext = context.contentResolver.getType(uri)?.let {
            when {
                it.contains("otf", ignoreCase = true) -> "otf"
                else -> "ttf"
            }
        } ?: "ttf"
        val dest = File(assetsDir(context), "custom_font_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        // Validate typeface before returning
        Typeface.createFromFile(dest)
        dest.absolutePath
    }.getOrNull()

    fun loadFontFamily(path: String?): FontFamily? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            FontFamily(Typeface.createFromFile(file))
        }.getOrNull()
    }

    fun importWallpaper(context: Context, uri: Uri): String? = runCatching {
        val dest = File(assetsDir(context), "wallpaper_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        if (loadBackgroundImage(dest.absolutePath) == null) {
            dest.delete()
            return null
        }
        dest.absolutePath
    }.getOrNull()

    fun loadBackgroundImage(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > MAX_IMAGE_DIMENSION || bounds.outHeight / sample > MAX_IMAGE_DIMENSION) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }
}
