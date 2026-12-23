package net.thunderbird.library.outlook.pst.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test

class RtfConverterTest {
    @Suppress("LongMethod")
    @Test
    fun `HTML code should be restored`() {
        // Arrange
        val rtf = """
            {\rtf1\ansi\ansicpg1251\fromhtml1 \deff0
            {\fonttbl
            {\f0\fmodern Courier New;}{\f1\fswiss Arial;}{\f2\fswiss\fcharset0 Arial;}}
            {\colortbl\red0\green0\blue0;\red0\green0\blue255;}
            {\*\htmltag64}
            \uc1\pard\plain\deftab360 \f0\fs24
            {\*\htmltag <HTML><head>\par
            <style>\par
            <!--\par
            /* Style Definitions */\par
            p.MsoNormal, li.MsoNormal \{font-family:Arial;\}\par
            -->\par
            </style>\par
            \tab <!-- This is a HTML comment.\par
            There is a horizontal tab (%x09) character before the comment, \par
            and some new line inside the comment. -->\par
            </head>\par
            <body>\par
            <p\par
            class="MsoNormal">}
            {\htmlrtf \f1 \htmlrtf0 Note the line break inside a P tag. {\*\htmltag <b>}{\htmlrtf \b \htmlrtf0
            This is a bold text{\*\htmltag </b>}} This is a normal text with a character references:
            {\*\htmltag &nbsp;}\htmlrtf \'a0\htmlrtf0  {\*\htmltag &lt;}\htmlrtf <\htmlrtf0  {\*\htmltag &uml;}\htmlrtf {\'a8}\htmlrtf0{\*\htmltag <br>\par
            }\htmlrtf\line\htmlrtf0
            characters which have special meaning in RTF: \{\}\\{\*\htmltag <br>\par
            }\htmlrtf\line\htmlrtf0\htmlrtf\par\htmlrtf0}
            {\*\htmltag </p>\par
            <ol>\par
                <li class="MsoNormal">}{\htmlrtf{{\*\pn\pnlvlbody\pndec\pnstart1\pnindent360{\pntxta.}}
            \li360\fi-360{\pntext 1.\tab} \f1 \htmlrtf0 This is a list item}{\*\htmltag \par
            }\htmlrtf\par}\htmlrtf0}
            {\*\htmltag </ol>\par
            </body>\par
            </HTML>\par }}
        """.trimIndent()

        // Act
        val result = convert(rtf)

        // Assert
        assertThat(result.isHtml).isEqualTo(true)
        assertThat(result.text.replace("\r\n", "\n")).isEqualTo(
            """
            <HTML><head>
            <style>
            <!--
            /* Style Definitions */
            p.MsoNormal, li.MsoNormal {font-family:Arial;}
            -->
            </style>
            ${'\t'}<!-- This is a HTML comment.
            There is a horizontal tab (%x09) character before the comment, 
            and some new line inside the comment. -->
            </head>
            <body>
            <p
            class="MsoNormal">Note the line break inside a P tag. <b>This is a bold text</b> This is a normal text with a character references:&nbsp; &lt; &uml;<br>
            characters which have special meaning in RTF: {}\<br>
            </p>
            <ol>
                <li class="MsoNormal">This is a list item
            </ol>
            </body>
            </HTML>

            """.trimIndent(),
        )
    }

    @Test
    fun `characters should be decoded with the charset of the font`() {
        val rtf = """{\rtf1\ansi\ansicpg1252{\fonttbl{\f0\fcharset0 A;}{\f1\fcharset204 B;}{\f2\fcharset128 C;}}""" +
            """\f0\'e9{\f1\'cf\'f0}\f2\'93\'fa\f0\'e9}"""

        assertThat(convert(rtf).text).isEqualTo("éПр日é")
    }

    @Test
    fun `Unicode characters should replace their alternatives`() {
        assertThat(convert("""{\rtf1\uc1 a\u8364?b{\uc2\u-10179\'3f\'3f\u-8704??}c\uc0\u233 d}""").text)
            .isEqualTo("a€b\uD83D\uDE00céd")
    }

    @Test
    fun `text should not contain formatting`() {
        val rtf = """{\rtf1{\stylesheet Normal;}{\info{\title X}}{\pict\bin5 }}{}}}{\*\unknown Y}""" +
            """\b Bold\b0  \ldblquote a\rdblquote""" +
            """\tab b\~c\line d\par}"""

        assertThat(convert(rtf)).isEqualTo(RtfContent("Bold “a”\tb\u00A0c\r\nd\r\n", isHtml = false))
    }

    @Test
    fun `incomplete documents should not cause problems`() {
        for (rtf in listOf("", "}", "}}}a", "{\\", "{\\'", "{\\'4", "{\\u", "{\\bin99999999999", "\\bin-5 a", "{{{{")) {
            convert(rtf)
        }
    }

    private fun convert(rtf: String) = RtfConverter.convert(rtf.toByteArray(Charsets.ISO_8859_1))
}
