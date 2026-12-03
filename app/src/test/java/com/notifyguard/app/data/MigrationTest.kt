package com.notifyguard.app.data

import com.notifyguard.app.data.local.AppDatabase
import com.notifyguard.app.data.local.DbMigrations
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * v1 (0.1.0) veritabanını Room'un dışa aktardığı 1.json şemasıyla gerçek SQLite'ta kurar, örnek veri koyar,
 * MIGRATION_1_2 SQL'ini çalıştırır ve sonucu 2.json (Room'un beklediği şema) ile tablo/sütun/anahtar/indeks
 * düzeyinde karşılaştırır. Ayrıca eski verinin aynen kaldığını doğrular.
 */
class MigrationTest {
    private val dir = File("schemas/com.notifyguard.app.data.local.AppDatabase")
    private fun schema(v: Int) = JSONObject(File(dir, "$v.json").readText()).getJSONObject("database")

    private fun create(conn: Connection, db: JSONObject) {
        val ents = db.getJSONArray("entities")
        conn.createStatement().use { st ->
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i)
                val t = e.getString("tableName")
                st.execute(e.getString("createSql").replace("\${TABLE_NAME}", t))
                val idx = e.optJSONArray("indices") ?: continue
                for (j in 0 until idx.length()) st.execute(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", t))
            }
        }
    }

    private fun describe(conn: Connection): Map<String, String> {
        val out = sortedMapOf<String, String>()
        val tables = mutableListOf<String>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('room_master_table','android_metadata')").use {
                while (it.next()) tables += it.getString(1)
            }
            for (t in tables) {
                val cols = mutableListOf<String>()
                st.executeQuery("PRAGMA table_info(`$t`)").use { while (it.next()) cols += "${it.getString("name")}:${it.getString("type")}:nn=${it.getInt("notnull")}:pk=${it.getInt("pk")}" }
                val fks = mutableListOf<String>()
                st.executeQuery("PRAGMA foreign_key_list(`$t`)").use { while (it.next()) fks += "${it.getString("from")}->${it.getString("table")}.${it.getString("to")}:${it.getString("on_delete")}" }
                val idx = mutableListOf<String>()
                st.executeQuery("PRAGMA index_list(`$t`)").use { while (it.next()) if (!it.getString("name").startsWith("sqlite_autoindex")) idx += "${it.getString("name")}:u=${it.getInt("unique")}" }
                out[t] = "cols=${cols.sorted()} fks=${fks.sorted()} idx=${idx.sorted()}"
            }
        }
        return out
    }

    private fun mem(): Connection = DriverManager.getConnection("jdbc:sqlite::memory:").also {
        it.createStatement().use { s -> s.execute("PRAGMA foreign_keys = ON") }
    }

    @Test fun schemaFilesMatchDatabaseVersion() {
        assertEquals(1, schema(1).getInt("version"))
        assertEquals(AppDatabase.VERSION, schema(2).getInt("version"))
        assertEquals(2, AppDatabase.MIGRATION_1_2.endVersion)
        assertEquals(1, AppDatabase.MIGRATION_1_2.startVersion)
    }

    @Test fun migration1to2_producesExactRoomV2Schema_andKeepsV1Data() {
        mem().use { v1 ->
            create(v1, schema(1))
            v1.createStatement().use { st ->
                st.execute("INSERT INTO app_rules (packageName, permanentMute, muteUntilEpochMs, snoozeStartedAtMs, alertMode, freezeMode, internetBlocked, keywordWhitelist, keywordBlacklist, updatedAt) VALUES ('com.instagram.android', 1, NULL, NULL, 'PASS_THROUGH', 'NONE', 1, '', 'kampanya', 5)")
                st.execute("INSERT INTO profiles (name, scheduleEnabled, manualActive, startMinute, endMinute, daysMask, packages, mute, alertMode, internetBlock, freezeMode, digestOnEnd) VALUES ('Uyku', 1, 0, 1380, 420, 127, 'com.instagram.android', 1, 'PASS_THROUGH', 0, 'NONE', 1)")
                st.execute("INSERT INTO muted_notifications (packageName, appLabel, title, text, postedAt, reason, reasonType) VALUES ('com.instagram.android', 'Instagram', 'Merhaba', 'x', 10, 'Kalıcı sessiz', 'PERMANENT')")
            }
            v1.createStatement().use { st -> DbMigrations.SQL_1_2.forEach { st.execute(it) } }

            mem().use { fresh ->
                create(fresh, schema(2))
                assertEquals("Migration sonrası şema Room v2 şemasıyla birebir aynı olmalı", describe(fresh), describe(v1))
            }
            v1.createStatement().use { st ->
                st.executeQuery("SELECT permanentMute, internetBlocked, keywordBlacklist FROM app_rules WHERE packageName='com.instagram.android'").use {
                    assertTrue(it.next()); assertEquals(1, it.getInt(1)); assertEquals(1, it.getInt(2)); assertEquals("kampanya", it.getString(3))
                }
                st.executeQuery("SELECT COUNT(*) FROM profiles").use { it.next(); assertEquals(1, it.getInt(1)) }
                st.executeQuery("SELECT COUNT(*) FROM muted_notifications").use { it.next(); assertEquals(1, it.getInt(1)) }
            }
        }
    }

    @Test fun groupTables_cascadeDeleteMembers() {
        mem().use { c ->
            create(c, schema(1))
            c.createStatement().use { st ->
                DbMigrations.SQL_1_2.forEach { st.execute(it) }
                st.execute("INSERT INTO app_groups (id, name, sortOrder, createdAt) VALUES (1, 'Sosyal Medya', 0, 1)")
                st.execute("INSERT INTO app_group_members (groupId, packageName, addedAt) VALUES (1, 'com.instagram.android', 1), (1, 'com.zhiliaoapp.musically', 2)")
                st.execute("INSERT OR IGNORE INTO app_group_members (groupId, packageName, addedAt) VALUES (1, 'com.instagram.android', 3)")
                st.executeQuery("SELECT COUNT(*) FROM app_group_members").use { it.next(); assertEquals(2, it.getInt(1)) }
                st.execute("DELETE FROM app_groups WHERE id = 1")
                st.executeQuery("SELECT COUNT(*) FROM app_group_members").use { it.next(); assertEquals(0, it.getInt(1)) }
            }
        }
    }
}
