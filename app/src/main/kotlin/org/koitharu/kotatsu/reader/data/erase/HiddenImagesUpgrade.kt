package org.koitharu.kotatsu.reader.data.erase

internal fun upgradeHiddenImages(from: Int, known: Set<String>, execute: (String) -> Unit) {
	for ((name, type) in mapOf(
		"signature" to "BLOB", "page_id" to "INTEGER", "y_start" to "REAL",
		"pad_top" to "REAL", "pad_bottom" to "REAL", "parent_id" to "INTEGER",
		"removes_rows" to "INTEGER", "colour" to "BLOB", "keypoints" to "BLOB",
	)) {
		if (name !in known) execute("ALTER TABLE hidden_images ADD COLUMN $name $type")
	}
	execute(
		"CREATE TABLE IF NOT EXISTS hidden_pages (page_id INTEGER NOT NULL PRIMARY KEY, " +
			"image_id INTEGER NOT NULL, FOREIGN KEY(image_id) REFERENCES hidden_images(id) ON DELETE CASCADE)",
	)
	execute("CREATE INDEX IF NOT EXISTS index_hidden_pages_image_id ON hidden_pages(image_id)")
	// Only derived scan results are regenerated. Preserve the reader's rules.
	execute("DROP TABLE IF EXISTS page_scans")
	execute(
		"CREATE TABLE page_scans (page_id INTEGER NOT NULL PRIMARY KEY, newest_rule_id INTEGER NOT NULL, " +
			"rule_ids TEXT NOT NULL, is_hidden INTEGER NOT NULL, source_width INTEGER NOT NULL, " +
			"source_height INTEGER NOT NULL, bands TEXT NOT NULL, patches TEXT NOT NULL, " +
			"scanned_at INTEGER NOT NULL, matcher_version INTEGER NOT NULL DEFAULT 0)",
	)
	execute("CREATE INDEX index_page_scans_scanned_at ON page_scans(scanned_at)")
	if (from < 5) {
		execute("DELETE FROM hidden_pages")
		execute("DELETE FROM hidden_images WHERE parent_id IS NOT NULL")
	}
}
