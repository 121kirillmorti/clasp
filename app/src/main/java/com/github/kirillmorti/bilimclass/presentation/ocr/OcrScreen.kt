/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * OCR: распознавание текста со страницы учебника по фото.
 * Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.presentation.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.github.kirillmorti.bilimclass.R
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

private const val MAX_IMAGE_SIDE = 2000
private const val OCR_LANGUAGES = "rus+kaz"
private const val SOURCE_GALLERY = "gallery"
private const val SOURCE_PHOTO = "photo"
const val OCR_SOURCE_PDF = "pdf"

/** EXIF-поворот снимается до масштабирования, иначе матрица поворота «съест» пиксели. */
private fun readExifRotation(context: Context, uri: Uri): Int = try {
    context.contentResolver.openInputStream(uri)?.use { input ->
        ExifInterface(input).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } ?: ExifInterface.ORIENTATION_NORMAL
} catch (e: Exception) {
    ExifInterface.ORIENTATION_NORMAL
}

/** Первое чтение — только размеры, второе — уже с inSampleSize (экономит память). */
private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longestSide / (sampleSize * 2) >= MAX_IMAGE_SIDE) sampleSize *= 2

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, options)
    }
}

/** Страница PDF уже сохранена в файл кэша: читаем её так же экономно, как галерейное фото. */
private fun decodeBitmapFile(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longestSide / (sampleSize * 2) >= MAX_IMAGE_SIDE) sampleSize *= 2

    return BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        },
    )
}

private fun rotateBitmap(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postScale(-1f, 1f)
            matrix.postRotate(90f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postScale(-1f, 1f)
            matrix.postRotate(270f)
        }
        else -> return source
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

/**
 * Приводим длинную сторону к 2000 px, переводим в серый и поднимаем контраст
 * (лuminance-матрица + смещение), чтобы кириллица читалась стабильнее.
 */
private fun toGrayHighContrast(source: Bitmap): Bitmap {
    val longestSide = maxOf(source.width, source.height)
    val scale = if (longestSide > MAX_IMAGE_SIDE) MAX_IMAGE_SIDE.toFloat() / longestSide else 1f
    val width = maxOf(1, (source.width * scale).toInt())
    val height = maxOf(1, (source.height * scale).toInt())
    val resized = if (scale != 1f) Bitmap.createScaledBitmap(source, width, height, true) else source

    val contrast = 1.5f
    val offset = 128f * (1f - contrast)
    val luminance = 0.299f
    val luminanceGreen = 0.587f
    val luminanceBlue = 0.114f
    val matrix = ColorMatrix(
        floatArrayOf(
            luminance * contrast, luminanceGreen * contrast, luminanceBlue * contrast, 0f, offset,
            luminance * contrast, luminanceGreen * contrast, luminanceBlue * contrast, 0f, offset,
            luminance * contrast, luminanceGreen * contrast, luminanceBlue * contrast, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val gray = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
    Canvas(gray).drawBitmap(resized, 0f, 0f, paint)
    if (resized !== source) resized.recycle()
    return gray
}

/** Раскладываем модели из assets в приватный каталог — оттуда Tesseract имеет право читать. */
private fun ensureTessData(context: Context) {
    val dir = File(context.filesDir, "tessdata")
    if (!dir.exists() && !dir.mkdirs()) throw IOException("Cannot create tessdata directory")

    for (name in arrayOf("rus.traineddata", "kaz.traineddata")) {
        val target = File(dir, name)
        if (target.exists() && target.length() > 0L) continue
        val temporary = File(dir, "$name.tmp")
        try {
            context.assets.open("tessdata/$name").use { input ->
                FileOutputStream(temporary).use { output -> input.copyTo(output) }
            }
            if (!temporary.renameTo(target)) throw IOException("Cannot install $name")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}

/**
 * Tesseract4Android 4.9.0: публичный конструктор TessBaseAPI(),
 * init(datapath: String, language: String): Boolean,
 * setImage(Bitmap), getUTF8Text(): String?, recycle().
 * Публичного newInstance(Context) / end() в этой версии нет: recycle() сам вызывает native End().
 */
private fun recognizeText(context: Context, bitmap: Bitmap): String {
    ensureTessData(context)
    val api = TessBaseAPI()
    return try {
        if (!api.init(context.filesDir.absolutePath, OCR_LANGUAGES)) {
            throw IllegalStateException(context.getString(R.string.ocr_init_error))
        }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        api.setImage(bitmap)
        api.getUTF8Text() ?: ""
    } finally {
        api.recycle()
    }
}

/** Пустой результат или менее 25% букв считаем мусором (случайные латинские символы). */
private fun hasEnoughLetters(text: String): Boolean {
    val meaningful = text.filter { !it.isWhitespace() }
    if (meaningful.isEmpty()) return false
    val letters = meaningful.count { it.isLetter() }
    return letters.toFloat() / meaningful.length >= 0.25f
}

@Composable
fun OcrScreen(
    modifier: Modifier = Modifier,
    imagePath: String? = null,
    page: Int = 1,
    source: String = SOURCE_GALLERY,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recognitionSource by remember { mutableStateOf(source) }
    var showJson by remember { mutableStateOf(false) }

    val jsonText = remember(text, recognitionSource, page, context) {
        JSONObject()
            .put("source", recognitionSource)
            .put("page", page.coerceAtLeast(1))
            .put("recognized_text", text)
            .put("request", context.getString(R.string.ocr_default_request))
            .toString(2)
    }

    fun startRecognition(sourceValue: String, uri: Uri? = null, photoBitmap: Bitmap? = null) {
        loading = true
        error = null
        text = ""
        showJson = false
        recognitionSource = sourceValue
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    val decoded = uri?.let { decodeBitmap(context, it) } ?: photoBitmap
                        ?: throw IOException(context.getString(R.string.ocr_decode_error))
                    val rotated = if (uri != null) {
                        rotateBitmap(decoded, readExifRotation(context, uri))
                    } else {
                        decoded
                    }
                    val processed = toGrayHighContrast(rotated)
                    try {
                        recognizeText(context, processed)
                    } finally {
                        processed.recycle()
                        if (rotated !== processed) rotated.recycle()
                        if (decoded !== rotated && decoded !== processed) decoded.recycle()
                    }
                }
                if (hasEnoughLetters(raw)) {
                    text = raw
                } else {
                    error = context.getString(R.string.ocr_not_recognized)
                }
            } catch (e: Exception) {
                error = context.getString(R.string.ocr_error) + ": " + (e.message ?: "")
            } finally {
                loading = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) startRecognition(SOURCE_GALLERY, uri = uri)
    }
    val cameraLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { photo ->
            if (photo != null) startRecognition(SOURCE_PHOTO, photoBitmap = photo)
        }

    // PDF → OCR: читалка сохранила страницу в filesDir/cache, распознаём один раз при входе.
    LaunchedEffect(imagePath) {
        val path = imagePath ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            // Относительное имя тоже поддерживаем: файл страницы лежит в cacheDir.
            val file = File(path).let { if (it.isAbsolute) it else File(context.cacheDir, it.name) }
            decodeBitmapFile(file.absolutePath)
        }
        startRecognition(source, photoBitmap = decoded)
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.ocr_headline),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.ocr_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { galleryLauncher.launch("image/*") }) {
                Text(stringResource(R.string.ocr_pick_photo))
            }
            OutlinedButton(onClick = { cameraLauncher.launch(null) }) {
                Text(stringResource(R.string.ocr_take_photo))
            }
            if (text.isNotBlank()) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(
                            context.getString(R.string.ocr_clipboard_label),
                            text,
                        ),
                    )
                }) {
                    Text(stringResource(R.string.ocr_copy))
                }
                OutlinedButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(
                        Intent.createChooser(intent, context.getString(R.string.ocr_share_title)),
                    )
                }) {
                    Text(stringResource(R.string.ocr_share))
                }
                OutlinedButton(onClick = { showJson = true }) {
                    Text(stringResource(R.string.ocr_show_json))
                }
            }
        }

        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (text.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        modifier = Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }

    if (showJson) {
        AlertDialog(
            onDismissRequest = { showJson = false },
            title = { Text(stringResource(R.string.ocr_json_title)) },
            text = {
                SelectionContainer {
                    Text(
                        text = jsonText,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showJson = false }) {
                    Text(stringResource(R.string.ocr_close))
                }
            },
        )
    }
}
