package net.thunderbird.feature.mail.message.composer.richtext

/**
 * The fonts that are available on most devices and computers.
 *
 * @property displayName The name of the font, which is the same in all languages.
 * @property css The font and similar ones, which are used if a device doesn't have it.
 */
enum class TextFont(val displayName: String, val css: String) {
    ARIAL("Arial", "Arial,Helvetica,sans-serif"),
    CALIBRI("Calibri", "Calibri,Carlito,sans-serif"),
    COURIER_NEW("Courier New", "'Courier New',Courier,monospace"),
    GEORGIA("Georgia", "Georgia,serif"),
    TIMES_NEW_ROMAN("Times New Roman", "'Times New Roman',Times,serif"),
    VERDANA("Verdana", "Verdana,Geneva,sans-serif"),
}
