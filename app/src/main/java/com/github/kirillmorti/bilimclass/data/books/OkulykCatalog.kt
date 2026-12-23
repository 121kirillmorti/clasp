/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * Каталог учебников okulyk.kz: разбор страниц классов и книг.
 */
package com.github.kirillmorti.bilimclass.data.books

data class OkulykBook(
    val id: String,
    val title: String,
    val subject: String,
    val language: String,
    val year: Int?,
    val pageUrl: String,
    val coverUrl: String?,
)

/** Чистый разбор HTML без Android: проверяется обычными тестами на сохранённой разметке сайта. */
object OkulykParser {
    private val ITEM = Regex(
        """<h3[^>]*>(.*?)</h3>|<a\s[^>]*?href="(https://okulyk\.kz/[^"]+)"[^>]*?class="book"[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val TITLE = Regex("""class="book-title"[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
    private val COVER = Regex("""<img[^>]*?\ssrc="([^"]+)"""")
    private val LANGUAGE = Regex("""class="flag[^"]*"[^>]*>(.*?)<""", RegexOption.DOT_MATCHES_ALL)
    private val YEAR = Regex("""((?:19|20)\d{2})\s*год""")
    private val ID = Regex("""/(\d+)/?$""")
    private val PDF = Regex("""https://(?:books|pdf)\.okulyk\.com/[^"'\s<>]+?\.pdf""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]+>")
    private val SPACES = Regex("""\s+""")
    private val ENTITY = Regex("""&(#x?[0-9a-fA-F]+|[a-z]+);""")

    fun parseClassPage(html: String): List<OkulykBook> {
        val list = html.substring(html.indexOf("class=\"book-list\"").coerceAtLeast(0))
        var subject = ""
        val books = LinkedHashMap<String, OkulykBook>()
        ITEM.findAll(list).forEach { match ->
            val (heading, url, body) = match.destructured
            if (url.isEmpty()) {
                subject = text(heading)
                return@forEach
            }
            val id = ID.find(url)?.groupValues?.get(1) ?: return@forEach
            val title = TITLE.find(body)?.groupValues?.get(1)?.let(::text)?.takeIf { it.isNotEmpty() }
                ?: return@forEach
            books.getOrPut(id) {
                OkulykBook(
                    id = id,
                    title = title,
                    subject = subject,
                    language = LANGUAGE.find(body)?.groupValues?.get(1)?.let(::text).orEmpty(),
                    year = YEAR.find(body)?.groupValues?.get(1)?.toIntOrNull(),
                    pageUrl = url,
                    coverUrl = COVER.find(body)?.groupValues?.get(1),
                )
            }
        }
        return books.values.toList()
    }

    /** null — на странице нет PDF: такие книги издательство раздаёт только со своего сайта. */
    fun parsePdfUrl(html: String): String? = PDF.find(html)?.value

    private fun text(raw: String): String =
        ENTITY.replace(TAG.replace(raw, " ")) { decodeEntity(it.groupValues[1]) }.replace(SPACES, " ").trim()

    private fun decodeEntity(name: String): String = when {
        name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::codePoint)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
        else -> when (name) {
            "amp" -> "&"
            "quot" -> "\""
            "apos" -> "'"
            "lt" -> "<"
            "gt" -> ">"
            "nbsp" -> " "
            "laquo" -> "«"
            "raquo" -> "»"
            "ndash" -> "–"
            "mdash" -> "—"
            else -> null
        }
    } ?: "&$name;"

    private fun codePoint(code: Int): String? =
        if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else null
}
