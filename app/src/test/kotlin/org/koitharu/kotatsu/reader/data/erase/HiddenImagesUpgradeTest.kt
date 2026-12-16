package org.koitharu.kotatsu.reader.data.erase

import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.DriverManager

class HiddenImagesUpgradeTest {
	@Test
	fun preservesRulesAndRebuildsOnlyDerivedScans() {
		Class.forName("org.sqlite.JDBC")
		for (from in 1..6) {
			DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
				db.createStatement().use { sql ->
					sql.execute("PRAGMA foreign_keys = ON")
					sql.execute("CREATE TABLE hidden_images (id INTEGER PRIMARY KEY, manga_title TEXT)")
					sql.execute("INSERT INTO hidden_images VALUES (42, 'Yomea')")
					if (from > 1) sql.execute("ALTER TABLE hidden_images ADD COLUMN signature BLOB")
					fun columns() = sql.executeQuery("PRAGMA table_info(hidden_images)").use { rows ->
						buildSet { while (rows.next()) add(rows.getString("name")) }
					}
					upgradeHiddenImages(from, columns()) { sql.execute(it) }
					assertEquals(11, columns().size)
					sql.execute("INSERT INTO hidden_pages VALUES (81, 42)")
					sql.execute("INSERT INTO page_scans VALUES (81, 42, '', 1, 30, 20, '', '', 15, 0)")
					upgradeHiddenImages(from, columns()) { sql.execute(it) }
					fun count(table: String) = sql.executeQuery("SELECT COUNT(*) FROM $table").use {
						it.next()
						it.getInt(1)
					}
					assertEquals(1, count("hidden_images WHERE id = 42 AND manga_title = 'Yomea'"))
					assertEquals(if (from < 5) 0 else 1, count("hidden_pages"))
					assertEquals(0, count("page_scans"))
				}
			}
		}
	}
}
