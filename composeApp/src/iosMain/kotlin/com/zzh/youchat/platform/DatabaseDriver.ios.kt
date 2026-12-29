package com.zzh.youchat.platform

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.zzh.youchat.db.YouChatDatabase

actual fun createSqlDriver(): SqlDriver {
    return NativeSqliteDriver(
        schema = YouChatDatabase.Schema,
        name = "youchat.db"
    )
}
