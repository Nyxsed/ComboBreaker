package ru.nyxsed.combobreaker.feature.photo

import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A line of text found on a picture: [x], [y] is the middle of its left end, [height] the height of
 * its letters, [angle] the direction it is written in, in degrees clockwise.
 */
data class TextLine(val text: String, val x: Float, val y: Float, val height: Float, val angle: Float = 0f)

/** A line that may be the title of a card, with the spellings to ask the card database about. */
data class TitleCandidate(
    val line: TextLine,
    val names: List<String>,
    /** The number written before the name in a deck list; `null` for the title of a card. */
    val listQuantity: Int?,
)

data class PrintingLine(val line: TextLine, val ref: PrintingRef)

/** Picks out of the text of a picture what can name a card: titles and the set lines at the bottom. */
object PhotoTextParser {

    private val LIST_LINE = Regex("^(\\d{1,2})\\s*[xX×]?\\s+(\\D.*)$")
    private val SET_SUFFIX = Regex("\\s*\\([A-Za-z0-9]{3,5}\\)(\\s+\\S+)*$")

    /** `MH2 • EN`: the dot between is read as various marks or not at all. */
    private val SET_LINE = Regex(
        "^([A-Z0-9]{3,5})\\s*[^A-Za-z0-9\\s]{0,2}\\s*(?:EN|RU|DE|FR|IT|ES|SP|PT|JA|JP|KO|KR|CS|CT|ZHS|ZHT|PH)",
    )

    /** The kinds of card printed on the type line, which is large text like the title. */
    private val TYPE_LINE = Regex(
        "^(?:(?:Basic|Legendary|Snow|World|Token|Emblem|Ongoing)\\s+)*" +
            "(?:Artifact|Battle|Creature|Enchantment|Instant|Kindred|Land|Planeswalker|Sorcery|Summon|Tribal)" +
            "(?:\\s+(?:Artifact|Battle|Creature|Enchantment|Instant|Kindred|Land|Planeswalker|Sorcery|Summon|Tribal))*" +
            "\\s*(?:[—–-].*)?$",
        RegexOption.IGNORE_CASE,
    )

    /** `087/254 U`, `479`, `R 0083`. */
    private val NUMBER_LINE = Regex(
        "^(?:[CURMLTSP]\\s+)?(\\d{1,4})(?:\\s*/\\s*\\d{1,4})?(?:\\s*[CURMLTSP])?$",
        RegexOption.IGNORE_CASE,
    )

    /** The words of a card title that are written in lowercase. */
    private val SMALL_WORDS = setOf(
        "a", "an", "and", "as", "at", "by", "for", "from", "in", "into", "of", "on", "or",
        "the", "to", "with", "who", "whose", "vs",
    )

    fun titles(lines: List<TextLine>): List<TitleCandidate> = lines.mapNotNull { line ->
        val text = line.text.trim()
        if (SET_LINE.containsMatchIn(text) || TYPE_LINE.containsMatchIn(text) ||
            NUMBER_LINE.containsMatchIn(numberText(text))
        ) {
            return@mapNotNull null
        }
        val list = LIST_LINE.find(text)
        val name = (list?.groupValues?.get(2) ?: text).replace(SET_SUFFIX, "").trim()
        if (!looksLikeTitle(name)) return@mapNotNull null
        // The rules text is a paragraph, a title stands alone. Deck lists are paragraphs too.
        if (list == null && lines.any { isInOneParagraph(line, it) }) return@mapNotNull null
        val names = spellings(name)
        if (names.isEmpty()) null else TitleCandidate(line, names, list?.groupValues?.get(1)?.toInt())
    }

    /** A title is written in capital letters; rules text is a sentence and ends with a full stop. */
    private fun looksLikeTitle(text: String): Boolean {
        if (text.endsWith(".")) return false
        return text.split(Regex("\\s+")).filter { it.isNotEmpty() }.withIndex().all { (index, raw) ->
            val word = raw.trim(',', ';', ':', '(', ')', '"', '«', '»', '…')
            word.isNotEmpty() && (
                word.first().isUpperCase() || word.first().isDigit() ||
                    (index > 0 && word.lowercase() in SMALL_WORDS)
                )
        }
    }

    /** The name as read, and without what the mana cost beside it may have been read as. */
    private fun spellings(text: String): List<String> {
        val words = text.split(Regex("\\s+"))
        val trimmed = words.dropLastWhile { word -> word.length <= 2 || word.none(Char::isLetter) || word.any(Char::isDigit) }
        return listOf(text, trimmed.joinToString(" "))
            .distinct()
            .filter { name -> name.length in 3..60 && name.count { it in 'A'..'Z' || it in 'a'..'z' } >= 3 }
    }

    fun printings(lines: List<TextLine>): List<PrintingLine> = lines.mapNotNull { setLine ->
        val set = SET_LINE.find(setLine.text.trim())?.groupValues?.get(1) ?: return@mapNotNull null
        val number = lines
            .mapNotNull { line -> NUMBER_LINE.find(numberText(line.text))?.let { line to it.groupValues[1] } }
            // The number is printed just above the set code.
            .filter { (line, _) ->
                val (along, below) = offset(line, setLine)
                below > 0 && below < setLine.height * 3f && abs(along) < setLine.height * 3
            }
            .minByOrNull { (line, _) -> hypot(line.x - setLine.x, line.y - setLine.y) }
            ?.second
            ?.trimStart('0')
        if (number.isNullOrEmpty()) null else PrintingLine(setLine, PrintingRef(set, number))
    }

    /** `O87` is `087` read wrong, and the digits of a number are never separated by a space. */
    private fun numberText(text: String): String = text.trim()
        .replace(Regex("^[OО](?=\\d)"), "0")
        .replace(Regex("(?<=\\d)\\s+(?=\\d)"), "")

    /** The set line of the card whose title is [title]; `null` when it was not read. */
    fun printingOf(title: TextLine, printings: List<PrintingLine>): PrintingLine? = printings
        .filter { (line, _) -> isBelowTitle(title, line) }
        .minByOrNull { (line, _) -> hypot(line.x - title.x, line.y - title.y) }

    /**
     * The set lines of the cards none of [titles] belongs to. A title and the set line of one card
     * share the left edge and are most of the card's height apart; each title takes one line.
     */
    fun withoutTitle(printings: List<PrintingLine>, titles: List<TextLine>): List<PrintingLine> {
        val pairs = titles.indices.flatMap { t ->
            printings.indices.mapNotNull { p ->
                val title = titles[t]
                val (_, below) = offset(title, printings[p].line)
                if (isBelowTitle(title, printings[p].line)) Triple(t, p, below) else null
            }
        }
        val takenTitles = mutableSetOf<Int>()
        val covered = mutableSetOf<Int>()
        for ((title, printing, _) in pairs.sortedBy { it.third }) {
            if (title !in takenTitles && printing !in covered) {
                takenTitles += title
                covered += printing
            }
        }
        return printings.filterIndexed { index, _ -> index !in covered }
    }

    private fun isBelowTitle(title: TextLine, line: TextLine): Boolean {
        val (along, below) = offset(title, line)
        return below > title.height * 6 && below < title.height * 35 && abs(along) < title.height * 4
    }

    private fun isInOneParagraph(line: TextLine, other: TextLine): Boolean {
        if (other === line) return false
        val ratio = other.height / line.height
        val (along, below) = offset(line, other)
        return ratio in 0.7f..1.4f &&
            abs(below) > line.height * 0.5f && abs(below) < line.height * 1.8f &&
            abs(along) < line.height * 2
    }

    /** Where [to] starts, seen from [from]: along its writing direction and below it. */
    private fun offset(from: TextLine, to: TextLine): Pair<Float, Float> {
        val radians = Math.toRadians(from.angle.toDouble())
        val cos = cos(radians).toFloat()
        val sin = sin(radians).toFloat()
        val dx = to.x - from.x
        val dy = to.y - from.y
        return (dx * cos + dy * sin) to (dy * cos - dx * sin)
    }
}
