package com.example.filemanageragent.data.local.query

import com.example.filemanageragent.domain.model.FileQueryCategory
import com.example.filemanageragent.domain.model.FileQuerySource
import com.example.filemanageragent.domain.model.LocalFileQuery
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileQuerySqlBuilderTest {
    @Test
    fun keepsUserKeywordsOutOfSqlText() {
        val query = LocalFileQuerySqlBuilder.build(
            LocalFileQuery(
                keywords = listOf("简历%_"),
                categories = setOf(FileQueryCategory.WORD),
                source = FileQuerySource.QQ,
                limit = 5,
            )
        )

        assertTrue(query.sql.contains("LIKE ?"))
        assertTrue(query.sql.contains("category IN (?)"))
        assertTrue(query.sql.contains("rootTreeUri = ?"))
        assertFalse(query.sql.contains("简历"))
        assertFalse(query.sql.contains("shizuku://"))
    }
}
