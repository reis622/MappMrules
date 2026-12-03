package com.notifyguard.app.data.local

/**
 * Saf SQL; birim testleri bu listeyi gerçek SQLite üzerinde çalıştırıp Room'un dışa aktardığı
 * v2 şemasıyla (app/schemas/.../2.json) birebir karşılaştırır.
 * v1 → v2: yalnızca yeni tablolar eklenir; mevcut kurallar, profiller ve geçmiş olduğu gibi kalır.
 */
object DbMigrations {
    val SQL_1_2: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `app_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `app_group_members` (`groupId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, " +
            "`addedAt` INTEGER NOT NULL, PRIMARY KEY(`groupId`, `packageName`), " +
            "FOREIGN KEY(`groupId`) REFERENCES `app_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_app_group_members_packageName` ON `app_group_members` (`packageName`)",
    )
}
