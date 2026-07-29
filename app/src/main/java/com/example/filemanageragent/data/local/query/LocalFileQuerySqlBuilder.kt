package com.example.filemanageragent.data.local.query

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.example.filemanageragent.data.shizuku.ShizukuQqContract
import com.example.filemanageragent.domain.model.FileQuerySortDirection
import com.example.filemanageragent.domain.model.FileQuerySortField
import com.example.filemanageragent.domain.model.FileQuerySource
import com.example.filemanageragent.domain.model.LocalFileQuery

object LocalFileQuerySqlBuilder {
    fun build(input: LocalFileQuery): SupportSQLiteQuery {
        val query = input.normalized()
        require(query.hasValidRanges()) { "文件查询的时间或大小范围无效" }

        val conditions = mutableListOf("`exists` = 1")
        val arguments = mutableListOf<Any?>()

        if (query.keywords.isNotEmpty()) {
            val keywordConditions = query.keywords.map { keyword ->
                val pattern = "%${keyword.escapeLikePattern()}%"
                arguments += pattern
                arguments += pattern
                arguments += pattern
                "(displayName LIKE ? ESCAPE '\\' OR note LIKE ? ESCAPE '\\' OR category LIKE ? ESCAPE '\\')"
            }
            conditions += "(${keywordConditions.joinToString(" OR ")})"
        }

        val persistedCategories = query.categories
            .flatMap { it.databaseValues }
            .distinct()
        if (persistedCategories.isNotEmpty()) {
            conditions += "category IN (${persistedCategories.joinToString(",") { "?" }})"
            arguments.addAll(persistedCategories)
        }

        query.modifiedAfterMillis?.let {
            conditions += "modifiedAtMillis >= ?"
            arguments += it
        }
        query.modifiedBeforeMillis?.let {
            conditions += "modifiedAtMillis < ?"
            arguments += it
        }
        query.minimumSizeBytes?.let {
            conditions += "sizeBytes >= ?"
            arguments += it
        }
        query.maximumSizeBytes?.let {
            conditions += "sizeBytes <= ?"
            arguments += it
        }
        if (query.favoriteOnly) {
            conditions += "isFavorite = 1"
        }

        when (query.source) {
            FileQuerySource.QQ -> {
                conditions += "rootTreeUri = ?"
                arguments += ShizukuQqContract.ROOT_URI
            }
            FileQuerySource.DOWNLOADS -> {
                conditions += "LOWER(COALESCE(parentUri, '')) LIKE ?"
                arguments += "%/download%"
            }
            FileQuerySource.DOCUMENTS -> {
                conditions += "LOWER(COALESCE(parentUri, '')) LIKE ?"
                arguments += "%/documents%"
            }
            null -> Unit
        }

        val orderColumn = when (query.sortField) {
            FileQuerySortField.MODIFIED_AT -> "modifiedAtMillis"
            FileQuerySortField.DISCOVERED_AT -> "discoveredAtMillis"
            FileQuerySortField.SIZE -> "sizeBytes"
            FileQuerySortField.NAME -> "displayName COLLATE NOCASE"
        }
        val orderDirection = when (query.sortDirection) {
            FileQuerySortDirection.ASC -> "ASC"
            FileQuerySortDirection.DESC -> "DESC"
        }

        val sql = buildString {
            append("SELECT * FROM files WHERE ")
            append(conditions.joinToString(" AND "))
            append(" ORDER BY ")
            append(orderColumn)
            append(' ')
            append(orderDirection)
            append(", id DESC LIMIT ?")
        }
        arguments += query.limit
        return SimpleSQLiteQuery(sql, arguments.toTypedArray())
    }

    private fun String.escapeLikePattern(): String =
        replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
}
