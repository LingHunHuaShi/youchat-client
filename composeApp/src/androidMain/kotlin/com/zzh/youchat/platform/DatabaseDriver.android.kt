package com.zzh.youchat.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.zzh.youchat.db.YouChatDatabase

actual fun createSqlDriver(): SqlDriver {
    return AndroidSqliteDriver(
        schema = YouChatDatabase.Schema,
        context = AndroidPlatformContext.requireContext(),
        name = "youchat.db"
    )
}
