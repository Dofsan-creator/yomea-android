package org.koitharu.kotatsu.reader.ui.site

/**
 * Keeps the reader's site page on the chapter's site and away from ad networks (0.2.8).
 *
 * Two rules, both on the user's request (ads that redirect to other sites are unpleasant):
 * - navigation: the page may only move within the site it was opened on (same registrable
 *   domain, sub-domains included). Redirections and pop-unders to other sites are dropped.
 * - requests: anything served by a known ad or pop-under network is not loaded.
 *
 * Nothing on the site itself is altered or removed; Cloudflare checks are served from the site's
 * own domain or loaded in frames, which these rules leave alone.
 */
object ReaderSiteFilter {

	/** Hosts (and their sub-domains) of ad, pop-under and tracking networks commonly found on reading sites. */
	private val AD_HOSTS = setOf(
		"doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
		"adnxs.com", "adsterra.com", "adsterratools.com", "propellerads.com", "propu.sh", "popads.net",
		"popcash.net", "exoclick.com", "exosrv.com", "juicyads.com", "trafficjunky.net", "trafficstars.com",
		"tsyndicate.com", "hilltopads.net", "clickadu.com", "onclickads.net", "onclckads.com", "adcash.com",
		"a-ads.com", "mgid.com", "taboola.com", "outbrain.com", "revcontent.com", "monetag.com",
		"highperformanceformat.com", "profitablecpmrate.com", "realsrv.com", "magsrv.com", "pemsrv.com",
		"ad-maven.com", "admaven.com", "bidgear.com", "galaksion.com", "richads.com", "pushame.com",
		"zeropark.com", "ero-advertising.com", "plugrush.com", "adspyglass.com",
	)

	fun isAdHost(host: String?): Boolean {
		val h = host?.lowercase()?.trimEnd('.') ?: return false
		return AD_HOSTS.any { ad -> h == ad || h.endsWith(".$ad") }
	}

	/** Registrable domain, approximated by the last two labels (three for a two-letter second level, e.g. co.uk). */
	fun siteOf(host: String?): String? {
		val labels = host?.lowercase()?.trimEnd('.')?.split('.')?.filter { it.isNotEmpty() } ?: return null
		if (labels.size <= 2) return labels.joinToString(".").ifEmpty { null }
		val keep = if (labels[labels.size - 2].length <= 3 && labels.last().length == 2) 3 else 2
		return labels.takeLast(keep).joinToString(".")
	}

	/** True when a top-level navigation from [siteHost] to [targetHost] stays on the same site. */
	fun isSameSite(siteHost: String?, targetHost: String?): Boolean {
		val site = siteOf(siteHost) ?: return false
		return siteOf(targetHost) == site
	}
}
