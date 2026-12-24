package net.thunderbird.feature.mail.message.composer.internal.richtext

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.fleeksoft.ksoup.Ksoup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TableHtmlReaderTest {
    @Test
    fun `should read formatting from classes`() {
        // Arrange
        val html = """
            <html xmlns:x="urn:schemas-microsoft-com:office:excel"><head>
            <link rel=File-List href="file:///C:/Users/user/clip_filelist.xml">
            <style><!--table {mso-displayed-decimal-separator:"\.";}
            td {color:black; font-weight:400; text-align:general; vertical-align:bottom;}
            .xl65 {font-weight:700; text-align:center; background:#FFC000; mso-pattern:black none;}
            .xl66 {color:red; font-style:italic; text-decoration:underline;}
            --></style></head><body><table border=0 width=128><!--StartFragment-->
            <col width=64 span=2>
            <tr height=20><td class=xl65>Item</td><td class=xl65>Price</td></tr>
            <tr height=20><td class=xl66>Apples</td><td align=right x:num="1.5" x:fmla="=SUM(A1:A2)">1.50</td></tr>
            <!--EndFragment--></table></body></html>
        """

        // Act
        val result = read(html)

        // Assert
        assertThat(result).isEqualTo(
            "<table><tbody>" +
                """<tr><td style="text-align:center;color:#000000;background-color:#ffc000"><b>Item</b></td>""" +
                """<td style="text-align:center;color:#000000;background-color:#ffc000"><b>Price</b></td></tr>""" +
                """<tr><td style="color:#ff0000"><i><u>Apples</u></i></td>""" +
                """<td style="text-align:right">1.50</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should read formatting from inline styles`() {
        // Arrange
        val html = """
            <google-sheets-html-origin><style type="text/css"><!--td {border: 1px solid #cccccc;}--></style>
            <table data-sheets-root="1"><colgroup><col width="100"/><col width="100"/></colgroup><tbody>
            <tr style="height:21px;">
            <td style="padding:2px;font-weight:bold;color:#ffffff;background-color:#0000ff;" data-sheets-value="1">A</td>
            <td style="padding:2px;text-align:right;">B<br>C</td></tr></tbody></table>
        """

        // Act
        val result = read(html)

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td style="color:#ffffff;background-color:#0000ff"><b>A</b></td>""" +
                """<td style="text-align:right">B<br>C</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should inherit formatting from rows and ignore default colors`() {
        // Arrange
        val html = """<table style="color: rgb(0, 0, 0); text-align: start"><tbody>""" +
            """<tr style="background: rgb(221, 238, 255); font-weight: 700"><td>a</td><th>b</th></tr>""" +
            """<tr style="background-color: white"><td>c</td><td><font color="#00FF00">d</font></td></tr></tbody></table>"""

        // Act
        val result = read(html)

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td style="color:#000000;background-color:#ddeeff"><b>a</b></td>""" +
                """<td style="color:#000000;background-color:#ddeeff"><b>b</b></td></tr>""" +
                """<tr><td>c</td><td style="color:#00ff00;background-color:#ffffff">d</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should choose a readable text color for filled cells`() {
        // Act
        val result = read("""<table><tr><td bgcolor="navy">a</td><td bgcolor="yellow">b</td></tr></table>""")

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td style="color:#ffffff;background-color:#000080">a</td>""" +
                """<td style="color:#000000;background-color:#ffff00">b</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should keep merged cells and add missing ones`() {
        // Act
        val result = read(
            "<table><tr><td rowspan=2>a</td><td colspan=2>b</td></tr><tr><td>c</td></tr><tr><td>d</td></tr></table>",
        )

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td rowspan="2">a</td><td colspan="2">b</td></tr>""" +
                "<tr><td>c</td><td></td></tr><tr><td>d</td><td></td><td></td></tr></tbody></table>",
        )
    }

    @Test
    fun `should keep cells merged with an empty row`() {
        // Act
        val result = read(
            """<table><col width=66><col width=111>
            <tr><td rowspan=2 class=xl35>No.</td><td rowspan=2 class=xl35>Code</td></tr>
            <tr>
            </tr>
            <tr><td class=xl25>1</td><td class=xl27 align=right>0</td></tr></table>""",
        )

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td rowspan="2">No.</td><td rowspan="2">Code</td></tr><tr></tr>""" +
                """<tr><td>1</td><td style="text-align:right">0</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should drop hidden rows, columns and cells`() {
        // Act
        val result = read(
            """<style>.h {display:none}</style><table><col><col style="display:none"><col>""" +
                "<tr><td>a</td><td>SECRET</td><td>b</td></tr>" +
                """<tr style="display:none"><td>SECRET</td><td>SECRET</td><td>SECRET</td></tr>""" +
                """<tr><td colspan=2>c</td><td><span class="h">SECRET</span>d</td></tr>""" +
                """<tr><td class="h">SECRET</td><td class="h">SECRET</td><td>e</td></tr></table>""",
        )

        // Assert
        assertThat(result).isEqualTo(
            "<table><tbody><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr>" +
                "<tr><td></td><td>e</td></tr></tbody></table>",
        )
    }

    @Test
    fun `should drop unsafe and hidden content`() {
        // Act
        val result = read(
            """<table onclick="alert(1)"><tr><td style="background:url(https://tracker.example/a.png)">""" +
                """<img src="https://tracker.example/b.png"><script>alert(1)</script>a</td>""" +
                """<td><a href="javascript:alert(1)">b</a> <a href="https://domain.example/">c</a></td>""" +
                """<td title="note" style="color:red;x:expression(alert(1))">d<!-- comment -->""" +
                """<div style="mso-element:comment-list">SECRET</div></td></tr></table>""",
        )

        // Assert
        assertThat(result).isEqualTo(
            """<table><tbody><tr><td>a</td><td>b <a href="https://domain.example/">c</a></td>""" +
                """<td style="color:#ff0000">d</td></tr></tbody></table>""",
        )
    }

    @Test
    fun `should read tables inside of tables as text`() {
        // Act
        val result = read("<table><tr><td>a<table><tr><td>b</td><td>c</td></tr></table></td><td>d</td></tr></table>")

        // Assert
        assertThat(result)
            .isEqualTo("<table><tbody><tr><td>a<br>b<br>c</td><td>d</td></tr></tbody></table>")
    }

    @Test
    fun `should not create huge tables from a few cells`() {
        // Act
        val result = read("<table>" + "<tr><td colspan=1000>a</td></tr>".repeat(101) + "</table>")

        // Assert
        assertThat(result).isNull()
    }

    @Test
    fun `should read its own output`() {
        // Arrange
        val document = Ksoup.parse(
            """<table><tr><td colspan=2 align=center><b>a</b> &lt;b&gt;</td></tr>""" +
                """<tr><td bgcolor=red>b<br>c</td><td><ul><li>d</li></ul></td></tr></table>""",
        )
        val table = TableHtmlReader(StyleSheet(), isPasting = true).read(document.body().child(0))

        // Act
        val result = read(table!!.toHtml(isCompact = false))

        // Assert
        assertThat(result).isNotNull()
        assertThat(result).isEqualTo(table.toHtml(isCompact = true))
    }

    private fun read(html: String): String? {
        val document = Ksoup.parse(html)
        val table = document.getElementsByTag("table").first()!!
        return TableHtmlReader(StyleSheet.of(document), isPasting = true).read(table)?.toHtml(isCompact = true)
    }
}
