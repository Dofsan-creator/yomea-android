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

	/**
	 * Hosts (and their sub-domains) of tracking and audience measurement services: they show
	 * nothing to the reader. Cloudflare's checks are served from challenges.cloudflare.com and the
	 * site's own domain, never from these.
	 */
	private val TRACKER_HOSTS = setOf(
		"googletagmanager.com", "google-analytics.com", "analytics.google.com", "cloudflareinsights.com",
		"hotjar.com", "clarity.ms", "scorecardresearch.com", "quantserve.com", "facebook.net",
		"connect.facebook.net", "yandex.ru", "mc.yandex.ru", "histats.com", "statcounter.com",
		"criteo.com", "criteo.net", "amazon-adsystem.com", "pubmatic.com", "rubiconproject.com",
		"casalemedia.com", "smartadserver.com", "teads.tv", "sharethrough.com",
	)

	/**
	 * Hides the ad blocks a site writes into its own page (affiliate product cards, ad slots),
	 * as ad blockers' element rules do. One style sheet, added once; the chapter is not touched.
	 */
	const val COSMETIC_SCRIPT = """(function(){if(document.getElementById('yomea-hide-ads'))return;
var s=document.createElement('style');s.id='yomea-hide-ads';
s.textContent='ins.adsbygoogle,[id^="div-gpt-ad"],[id^="google_ads_iframe"],[id^="aswift_"],'+
'aside:has(a[href*="amazon."][href*="tag="]),ul:has(>li>a[href*="amazon."][href*="tag="]),'+
'div:has(>a[href*="amazon."][href*="tag="]+a[href*="amazon."][href*="tag="]){display:none!important}';
(document.head||document.documentElement).appendChild(s);})();"""

	fun isAdHost(host: String?): Boolean = matches(host, AD_HOSTS)

	fun isTrackerHost(host: String?): Boolean = matches(host, TRACKER_HOSTS)

	/** Requests the site page does not load: ad networks and trackers. */
	fun isBlockedHost(host: String?): Boolean = isAdHost(host) || isTrackerHost(host)

	private fun matches(host: String?, hosts: Set<String>): Boolean {
		val h = host?.lowercase()?.trimEnd('.') ?: return false
		return hosts.any { ad -> h == ad || h.endsWith(".$ad") }
	}

	/**
	 * The chapter a page of the site belongs to, among [chapters] (id to url, relative or absolute):
	 * the one whose address is the page's address or a parent of it (…/chapter-2/ for …/chapter-2/page-3/).
	 * When several match, the longest address wins. Null when the page is not a chapter.
	 */
	fun chapterOf(pageUrl: String, chapters: List<Pair<Long, String>>): Long? {
		val page = pathOf(pageUrl) ?: return null
		var best: Long? = null
		var bestLength = 0
		for ((id, url) in chapters) {
			val path = pathOf(url) ?: continue
			if (path.length <= 1) continue
			if ((page == path || page.startsWith("$path/")) && path.length > bestLength) {
				best = id
				bestLength = path.length
			}
		}
		return best
	}

	/**
	 * Path of an address, lower case, without query, fragment, trailing slash or page segment: a chapter's
	 * address often names its first page (…/chapter-3/page-1/), and the site's other pages of it name theirs.
	 */
	internal fun pathOf(url: String): String? {
		val noScheme = url.substringAfter("://", url)
		val path = if (url.contains("://")) "/" + noScheme.substringAfter('/', "") else noScheme
		return path.substringBefore('#').substringBefore('?').trimEnd('/').lowercase()
			.replace(PAGE_SEGMENT, "")
			.ifEmpty { "/" }
	}

	private val PAGE_SEGMENT = Regex("/(?:page|p)[-_]?\\d+$")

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
