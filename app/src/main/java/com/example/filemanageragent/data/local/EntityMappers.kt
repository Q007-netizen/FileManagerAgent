package com.example.filemanageragent.data.local

import com.example.filemanageragent.data.local.entity.FileActivityEntity
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.local.entity.ManagedDirectoryEntity
import com.example.filemanageragent.domain.model.FileActivity
import com.example.filemanageragent.domain.model.IndexedFile
import com.example.filemanageragent.domain.model.ManagedDirectory
import com.example.filemanageragent.data.local.entity.TrashEntity
import com.example.filemanageragent.domain.model.TrashItem

fun FileEntity.toDomain() = IndexedFile(
    id = id,
    fileUid = fileUid,
    syncVersion = syncVersion,
    displayName = displayName,
    uri = uri,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    modifiedAtMillis = modifiedAtMillis,
    discoveredAtMillis = discoveredAtMillis,
    category = category,
    sha256 = sha256,
    isFavorite = isFavorite,
    note = note,
    isProcessed = isProcessed,
    rootTreeUri = rootTreeUri,
    parentUri = parentUri,
)

fun FileActivityEntity.toDomain() = FileActivity(
    id = id,
    action = action,
    fileName = fileName,
    detail = detail,
    occurredAtMillis = occurredAtMillis,
    fileId = fileId,
    fileUri = fileUri,
)

fun ManagedDirectoryEntity.toDomain() = ManagedDirectory(treeUri, displayName, grantedAtMillis, lastScannedAtMillis)

fun TrashEntity.toDomain() = TrashItem(id, originalName, mimeType, sizeBytes, trashedAtMillis, expiresAtMillis)
