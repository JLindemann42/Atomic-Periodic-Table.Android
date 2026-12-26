package com.jlindemann.science.learn

import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * The guides' illustrations: an SVG drawing written into the post, kept as a picture (as the web
 * Learn page does, `learn.js`: `drawing`).
 *
 * The drawing is written out again from an allowlist, as XML, so nothing in it can run or fetch:
 * no scripts, no event attributes, no foreign content, no links or references outside the drawing
 * itself. Writing it out also puts back what the HTML parser took away, which lowercases every
 * name (`viewBox` came out as `viewbox`, which no SVG renderer reads).
 *
 * Pure, so it can be tested on the posts as the homepage sends them.
 */
object SvgMarkup {

    /** A drawing ready to draw, with its proportions and its description. */
    data class Drawing(val markup: String, val ratio: Float?, val label: String?)

    /** The drawing in [svg], or null when there is nothing in it to draw. */
    fun drawing(svg: Element): Drawing? {
        val out = StringBuilder()
        val viewBox = svg.attr("viewbox").split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
        val box = viewBox.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
        // Markers that turn round at the start of a line, which not every renderer can do: a copy turned
        // by hand stands in for them where a line starts with one.
        val reversed = svg.select("marker").filter { it.attr("orient").equals("auto-start-reverse", true) }
            .mapNotNull { it.id().takeIf(String::isNotBlank) }.toSet()
        write(svg, out, root = true, box = box, reversed = reversed)
        if (!out.contains("<rect") && !out.contains("<path") && !out.contains("<circle") &&
            !out.contains("<line") && !out.contains("<text") && !out.contains("<poly") && !out.contains("<ellipse")
        ) return null
        val label = svg.attr("aria-label").takeIf { it.isNotBlank() }
            ?: svg.selectFirst("title")?.text()?.takeIf { it.isNotBlank() }
        return Drawing(out.toString(), box?.let { it[3] / it[2] }, label?.trim())
    }

    private fun write(element: Element, out: StringBuilder, root: Boolean, box: List<Float>?, reversed: Set<String>) {
        val name = TAGS[element.normalName()] ?: return
        out.append('<').append(name)
        // The drawings ask for the page's own font (system-ui), which a renderer outside a browser does not know
        // and would draw as serif; sans-serif is what they look like on the website.
        if (root) out.append(" xmlns=\"http://www.w3.org/2000/svg\" font-family=\"sans-serif\"")
        for (attribute in element.attributes()) {
            val key = attribute.key.lowercase()
            val value = attribute.value
            if (!isSafe(key, value)) continue
            // Sized by its view box below, so that the picture keeps its proportions at any width.
            if (root && (key == "width" || key == "height" || key == "style")) continue
            val written = when {
                key == "orient" && value.equals("auto-start-reverse", true) -> "auto"
                key == "marker-start" -> startMarker(value, reversed)
                key == "style" -> value.split(';').filter { declaration ->
                    val property = declaration.substringBefore(':').trim().lowercase()
                    property.isNotEmpty() && property !in DROPPED_STYLES
                }.joinToString(";")
                else -> value
            }
            out.append(' ').append(ATTRIBUTES[key] ?: key).append("=\"").append(escape(written)).append('"')
        }
        if (root && box != null) {
            out.append(" width=\"").append(number(box[2])).append("\" height=\"").append(number(box[3])).append('"')
        }
        out.append('>')
        for (node in element.childNodes()) {
            when (node) {
                is Element -> write(node, out, root = false, box = null, reversed = reversed)
                is TextNode -> if (name in TEXT_TAGS) out.append(escape(node.wholeText))
            }
        }
        // The turned copies, next to the markers they copy.
        if (name == "defs") {
            for (marker in element.select("marker").filter { it.id() in reversed }) {
                out.append(turned(marker, reversed))
            }
        }
        out.append("</").append(name).append('>')
    }

    /** A marker used at the start of a line, pointed at its turned copy when it needs one. */
    private fun startMarker(value: String, reversed: Set<String>): String {
        val id = Regex("url\\(\\s*#([^)\\s]+)\\s*\\)").find(value)?.groupValues?.get(1) ?: return value
        return if (id in reversed) "url(#$id$REVERSED)" else value
    }

    /** [marker] turned half round its reference point, which is what `auto-start-reverse` does at a start. */
    private fun turned(marker: Element, reversed: Set<String>): String {
        val copy = StringBuilder()
        val inner = StringBuilder()
        for (child in marker.children()) write(child, inner, root = false, box = null, reversed = reversed)
        val refX = marker.attr("refx").toFloatOrNull() ?: 0f
        val refY = marker.attr("refy").toFloatOrNull() ?: 0f
        copy.append("<marker id=\"").append(escape(marker.id() + REVERSED)).append('"')
        for (attribute in marker.attributes()) {
            val key = attribute.key.lowercase()
            if (key == "id" || key == "orient" || !isSafe(key, attribute.value)) continue
            copy.append(' ').append(ATTRIBUTES[key] ?: key).append("=\"").append(escape(attribute.value)).append('"')
        }
        copy.append(" orient=\"auto\"><g transform=\"rotate(180 ")
            .append(number(refX)).append(' ').append(number(refY)).append(")\">")
            .append(inner).append("</g></marker>")
        return copy.toString()
    }

    private fun isSafe(key: String, value: String): Boolean {
        if (key.startsWith("on")) return false
        if (key == "href" || key == "xlink:href") return value.startsWith("#")
        if (key.startsWith("xmlns") || key == "class" || key == "role" || key == "tabindex") return false
        // A paint or clip from inside the drawing is fine; one from anywhere else is a fetch.
        if (Regex("url\\(\\s*['\"]?(?!#)", RegexOption.IGNORE_CASE).containsMatchIn(value)) return false
        if (value.contains("javascript:", ignoreCase = true)) return false
        return true
    }

    private fun number(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

    private fun escape(text: String): String = buildString(text.length) {
        for (c in text) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }

    private const val REVERSED = "-start"

    /** What a page's CSS means and a drawing does not: sizing to the page. */
    private val DROPPED_STYLES = setOf("max-width", "max-height", "width", "height")

    /** The elements a drawing may have, by the name the HTML parser gives them, with their SVG names. */
    private val TAGS = listOf(
        "svg", "g", "defs", "title", "desc", "marker", "path", "rect", "circle", "ellipse", "line", "polyline",
        "polygon", "text", "tspan", "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern",
        "symbol", "use"
    ).associateBy { it.lowercase() }

    /** Where the text of an element is part of the drawing. */
    private val TEXT_TAGS = setOf("text", "tspan", "title", "desc")

    /** The SVG attributes whose names have capitals, by the lowercased name the HTML parser gives them. */
    private val ATTRIBUTES = listOf(
        "viewBox", "preserveAspectRatio", "refX", "refY", "markerWidth", "markerHeight", "markerUnits",
        "gradientUnits", "gradientTransform", "spreadMethod", "patternUnits", "patternContentUnits",
        "patternTransform", "clipPathUnits", "maskUnits", "maskContentUnits", "textLength", "lengthAdjust",
        "startOffset", "stdDeviation", "pathLength"
    ).associateBy { it.lowercase() }
}
