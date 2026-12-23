package com.github.kirillmorti.bilimclass.data

import com.github.kirillmorti.bilimclass.data.books.OkulykParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OkulykParserTest {
    private val page = """
        <div class="book-list"><h3 class="t">Математика</h3>
        <a href="https://okulyk.kz/matematika/271/" class="book" title="x"><img alt="" src="https://okulyk.kz/c/271.jpg">
        <span class="flag ru">Русский</span><span class="book-title">Математика &laquo;6 класс&raquo;</span> 2018 год</a>
        <a href="https://okulyk.kz/matematika/271/" class="book"><span class="book-title">Дубль</span></a>
        <h3>Қазақ тілі</h3>
        <a href="https://okulyk.kz/kaz/300/" class="book"><span class="book-title">Қазақ тілі</span></a></div>
    """.trimIndent()

    @Test
    fun `class page gives books grouped by heading without duplicates`() {
        val books = OkulykParser.parseClassPage(page)
        assertEquals(listOf("271", "300"), books.map { it.id })
        assertEquals("Математика «6 класс»", books[0].title)
        assertEquals("Математика", books[0].subject)
        assertEquals("Русский", books[0].language)
        assertEquals(2018, books[0].year)
        assertEquals("https://okulyk.kz/c/271.jpg", books[0].coverUrl)
        assertEquals("Қазақ тілі", books[1].subject)
        assertNull(books[1].year)
    }

    @Test
    fun `pdf address is taken from the page and not guessed`() {
        assertEquals(
            "https://books.okulyk.com/1094/1094-4cafc.pdf",
            OkulykParser.parsePdfUrl("""<a href="https://books.okulyk.com/1094/1094-4cafc.pdf">PDF</a>"""),
        )
        assertNull(OkulykParser.parsePdfUrl("""<a href="https://publisher.kz/book">Сайт</a>"""))
    }
}
