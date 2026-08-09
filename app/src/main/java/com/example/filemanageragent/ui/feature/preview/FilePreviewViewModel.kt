package com.example.filemanageragent.ui.feature.preview

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.domain.model.IndexedFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class TextPreviewContent(
    val text: String,
    val charsetName: String,
    val truncated: Boolean,
)

data class FilePreviewUiState(
    val file: IndexedFile? = null,
    val kind: FilePreviewKind? = null,
    val text: TextPreviewContent? = null,
    val bitmap: Bitmap? = null,
    val pdfPageIndex: Int = 0,
    val pdfPageCount: Int = 0,
    val isLoading: Boolean = true,
    val error: String? = null,
)

class FilePreviewViewModel(
    context: Context,
    private val repository: FileRepository,
    private val fileId: Long,
) : ViewModel() {
    private val appContext = context.applicationContext
    private val bitmapBudget = PreviewBitmapBudget.forDevice(appContext)
    private val mutableState = MutableStateFlow(FilePreviewUiState())
    val uiState: StateFlow<FilePreviewUiState> = mutableState.asStateFlow()

    private val pdfMutex = Mutex()
    private var pdfDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var pdfTemporaryFile: File? = null
    private var pdfPageJob: Job? = null
    private var openedRecorded = false

    init {
        viewModelScope.launch { loadPreview() }
    }

    fun showPreviousPdfPage() = showPdfPage(mutableState.value.pdfPageIndex - 1)

    fun showNextPdfPage() = showPdfPage(mutableState.value.pdfPageIndex + 1)

    fun retry() {
        viewModelScope.launch { loadPreview() }
    }

    private suspend fun loadPreview() {
        pdfPageJob?.cancelAndJoin()
        pdfPageJob = null
        closePdf()
        mutableState.value = FilePreviewUiState(isLoading = true)
        val file = repository.observeFile(fileId).first()
        if (file == null) {
            mutableState.value = FilePreviewUiState(isLoading = false, error = "文件不存在或已被移动")
            return
        }
        if (!openedRecorded) {
            repository.recordFileOpened(fileId)
            openedRecorded = true
        }
        val kind = filePreviewKind(file)
        mutableState.value = FilePreviewUiState(file = file, kind = kind, isLoading = true)

        runCatching {
            when (kind) {
                FilePreviewKind.IMAGE -> {
                    val bitmap = withContext(Dispatchers.IO) { decodeImage(file) }
                    mutableState.value = mutableState.value.copy(bitmap = bitmap, isLoading = false)
                }
                FilePreviewKind.TEXT -> {
                    val text = withContext(Dispatchers.IO) { readText(file) }
                    mutableState.value = mutableState.value.copy(text = text, isLoading = false)
                }
                FilePreviewKind.PDF -> loadPdf(file)
                FilePreviewKind.ZIP -> error("请使用压缩包目录预览")
                FilePreviewKind.EXTERNAL -> error("该格式需要使用其他应用打开")
            }
        }.onFailure { error ->
            mutableState.value = mutableState.value.copy(
                isLoading = false,
                error = error.toPreviewErrorMessage("无法预览文件"),
            )
        }
    }

    fun showPdfPage(index: Int) {
        val pageCount = mutableState.value.pdfPageCount
        if (index !in 0 until pageCount || index == mutableState.value.pdfPageIndex) return
        pdfPageJob?.cancel()
        pdfPageJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val bitmap = withContext(Dispatchers.IO) {
                    pdfMutex.withLock {
                        renderPdfPage(requireNotNull(pdfRenderer) { "PDF 已关闭" }, index)
                    }
                }
                mutableState.update {
                    it.copy(bitmap = bitmap, pdfPageIndex = index, isLoading = false)
                }
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                mutableState.update {
                    it.copy(isLoading = false, error = error.toPreviewErrorMessage("无法渲染 PDF 页面"))
                }
            }
        }
    }

    private suspend fun loadPdf(file: IndexedFile) {
        val result = withContext(Dispatchers.IO) {
            pdfMutex.withLock {
                val renderer = openPdfRenderer(file)
                require(renderer.pageCount > 0) { "PDF 没有可显示的页面" }
                renderer.pageCount to renderPdfPage(renderer, 0)
            }
        }
        mutableState.value = mutableState.value.copy(
            bitmap = result.second,
            pdfPageIndex = 0,
            pdfPageCount = result.first,
            isLoading = false,
        )
    }

    private fun decodeImage(file: IndexedFile): Bitmap {
        val uri = Uri.parse(file.uri)
        val source = if (uri.scheme == ContentResolver.SCHEME_FILE) {
            ImageDecoder.createSource(File(requireNotNull(uri.path) { "图片路径无效" }))
        } else {
            ImageDecoder.createSource(appContext.contentResolver, uri)
        }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val targetSize = calculatePreviewTargetSize(
                sourceWidth = info.size.width,
                sourceHeight = info.size.height,
                maxWidth = bitmapBudget.maxImageDimension,
                maxHeight = bitmapBudget.maxImageDimension,
                maxPixels = bitmapBudget.maxPixels,
                allowUpscale = false,
            )
            if (targetSize.width != info.size.width || targetSize.height != info.size.height) {
                decoder.setTargetSize(targetSize.width, targetSize.height)
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
            if (bitmapBudget.isLowRamDevice) {
                decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM)
            }
        }
    }

    private fun readText(file: IndexedFile): TextPreviewContent {
        val bytes = openInputStream(file).use { input -> readLimited(input, MAX_TEXT_PREVIEW_BYTES + 1) }
        val truncated = bytes.size > MAX_TEXT_PREVIEW_BYTES
        val visibleBytes = if (truncated) bytes.copyOf(MAX_TEXT_PREVIEW_BYTES) else bytes
        val (text, charset) = decodeText(visibleBytes)
        return TextPreviewContent(
            text = text.replace("\r\n", "\n").replace('\r', '\n'),
            charsetName = charset.displayName(),
            truncated = truncated,
        )
    }

    private fun decodeText(bytes: ByteArray): Pair<String, Charset> {
        val bom = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                Triple(Charsets.UTF_8, 3, bytes.size - 3)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                Triple(Charsets.UTF_16LE, 2, bytes.size - 2)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                Triple(Charsets.UTF_16BE, 2, bytes.size - 2)
            else -> null
        }
        if (bom != null) {
            return String(bytes, bom.second, bom.third, bom.first) to bom.first
        }

        val charsets = listOf("UTF-8", "GB18030", "GBK")
            .mapNotNull { name -> runCatching { Charset.forName(name) }.getOrNull() }
            .distinctBy { it.name() }
        charsets.forEach { charset ->
            val decoded = runCatching {
                charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
            }.getOrNull()
            if (decoded != null) return decoded to charset
        }
        return String(bytes, Charsets.UTF_8) to Charsets.UTF_8
    }

    private fun openPdfRenderer(file: IndexedFile): PdfRenderer {
        val directDescriptor = runCatching { openParcelFileDescriptor(file) }.getOrNull()
        if (directDescriptor != null) {
            val directRenderer = runCatching { PdfRenderer(directDescriptor) }.getOrNull()
            if (directRenderer != null) {
                pdfDescriptor = directDescriptor
                pdfRenderer = directRenderer
                return directRenderer
            }
            directDescriptor.close()
        }

        val temporary = File.createTempFile("pdf-preview-", ".pdf", appContext.cacheDir)
        try {
            openInputStream(file).use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        require(copied <= MAX_PDF_COPY_BYTES) { "PDF 过大，无法建立预览副本" }
                        output.write(buffer, 0, read)
                    }
                }
            }
            val descriptor = ParcelFileDescriptor.open(temporary, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(descriptor)
            pdfTemporaryFile = temporary
            pdfDescriptor = descriptor
            pdfRenderer = renderer
            return renderer
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    private fun renderPdfPage(renderer: PdfRenderer, index: Int): Bitmap {
        val page = renderer.openPage(index)
        try {
            val width = page.width.coerceAtLeast(1)
            val height = page.height.coerceAtLeast(1)
            val targetSize = calculatePreviewTargetSize(
                sourceWidth = width,
                sourceHeight = height,
                maxWidth = bitmapBudget.maxPdfWidth,
                maxHeight = bitmapBudget.maxPdfHeight,
                maxPixels = bitmapBudget.maxPixels,
                allowUpscale = true,
            )
            val bitmap = Bitmap.createBitmap(
                targetSize.width,
                targetSize.height,
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        } finally {
            page.close()
        }
    }

    private fun openInputStream(file: IndexedFile): InputStream {
        val uri = Uri.parse(file.uri)
        return if (uri.scheme == ContentResolver.SCHEME_FILE) {
            FileInputStream(File(requireNotNull(uri.path) { "文件路径无效" }))
        } else {
            requireNotNull(appContext.contentResolver.openInputStream(uri)) { "无法读取文件" }
        }
    }

    private fun openParcelFileDescriptor(file: IndexedFile): ParcelFileDescriptor {
        val uri = Uri.parse(file.uri)
        return if (uri.scheme == ContentResolver.SCHEME_FILE) {
            ParcelFileDescriptor.open(
                File(requireNotNull(uri.path) { "文件路径无效" }),
                ParcelFileDescriptor.MODE_READ_ONLY,
            )
        } else {
            requireNotNull(appContext.contentResolver.openFileDescriptor(uri, "r")) { "无法打开 PDF" }
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream(minOf(limit, DEFAULT_BUFFER_SIZE * 4))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (output.size() < limit) {
            val read = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun Throwable.toPreviewErrorMessage(fallback: String): String =
        if (this is OutOfMemoryError) {
            "设备可用内存不足，已停止生成预览。请关闭其他应用后重试"
        } else {
            message?.takeIf(String::isNotBlank) ?: fallback
        }

    private fun closePdf() {
        runCatching { pdfRenderer?.close() }
        runCatching { pdfDescriptor?.close() }
        pdfRenderer = null
        pdfDescriptor = null
        pdfTemporaryFile?.delete()
        pdfTemporaryFile = null
    }

    override fun onCleared() {
        closePdf()
        super.onCleared()
    }

    companion object {
        fun factory(
            context: Context,
            repository: FileRepository,
            fileId: Long,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FilePreviewViewModel(context, repository, fileId) as T
        }

        private const val MAX_TEXT_PREVIEW_BYTES = 1024 * 1024
        private const val MAX_PDF_COPY_BYTES = 200L * 1024 * 1024
    }
}
