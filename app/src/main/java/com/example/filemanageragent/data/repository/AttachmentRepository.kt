package com.example.filemanageragent.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.filemanageragent.data.remote.AttachmentDto
import com.example.filemanageragent.data.remote.FileMateApiService
import com.example.filemanageragent.data.remote.apiResult
import com.example.filemanageragent.data.remote.apiUnitResult
import java.io.FileNotFoundException
import java.util.UUID
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source

interface AttachmentRepository {
    suspend fun uploadAttachment(
        conversationId: String,
        uri: Uri,
        clientAttachmentId: String = UUID.randomUUID().toString(),
    ): Result<AttachmentDto>
    suspend fun getAttachment(attachmentId: String): Result<AttachmentDto>
    suspend fun deleteAttachment(attachmentId: String): Result<Unit>
}

class BackendAttachmentRepository(
    context: Context,
    private val api: FileMateApiService,
) : AttachmentRepository {
    private val contentResolver = context.applicationContext.contentResolver

    override suspend fun uploadAttachment(
        conversationId: String,
        uri: Uri,
        clientAttachmentId: String,
    ): Result<AttachmentDto> {
        val metadata = contentResolver.metadata(uri)
        val requestBody = ContentUriRequestBody(
            contentResolver = contentResolver,
            uri = uri,
            mediaType = metadata.mimeType.toMediaTypeOrNull(),
            declaredLength = metadata.sizeBytes,
        )
        val filePart = MultipartBody.Part.createFormData("file", metadata.fileName, requestBody)
        val idPart = clientAttachmentId.toRequestBody("text/plain".toMediaTypeOrNull())
        return apiResult { api.uploadAttachment(conversationId, filePart, idPart) }
    }

    override suspend fun getAttachment(attachmentId: String): Result<AttachmentDto> =
        apiResult { api.getAttachment(attachmentId) }

    override suspend fun deleteAttachment(attachmentId: String): Result<Unit> =
        apiUnitResult { api.deleteAttachment(attachmentId) }
}

private data class ContentMetadata(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

private fun ContentResolver.metadata(uri: Uri): ContentMetadata {
    var name: String? = null
    var size = -1L
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIndex >= 0) name = cursor.getString(nameIndex)
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
        }
    }
    return ContentMetadata(
        fileName = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "attachment",
        mimeType = getType(uri) ?: "application/octet-stream",
        sizeBytes = size,
    )
}

private class ContentUriRequestBody(
    private val contentResolver: ContentResolver,
    private val uri: Uri,
    private val mediaType: MediaType?,
    private val declaredLength: Long,
) : RequestBody() {
    override fun contentType(): MediaType? = mediaType
    override fun contentLength(): Long = declaredLength

    override fun writeTo(sink: BufferedSink) {
        val input = contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("无法读取所选文件：$uri")
        input.source().use { source -> sink.writeAll(source) }
    }
}
