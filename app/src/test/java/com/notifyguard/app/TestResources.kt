package com.notifyguard.app

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Unit-test stand-in for Android resources: reads res/values[-xx]/strings.xml and installs it into [Tx]. */
object TestResources {
    class Table(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>)

    fun load(lang: String): Table {
        val dir = if (lang == "tr") "values" else "values-$lang"
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        val strings = mutableMapOf<String, String>()
        val plurals = mutableMapOf<String, Map<String, String>>()
        val root = doc.documentElement.childNodes
        for (i in 0 until root.length) {
            val e = root.item(i) as? Element ?: continue
            when (e.tagName) {
                "string" -> strings[e.getAttribute("name")] = unescape(e.textContent)
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    plurals[e.getAttribute("name")] = (0 until items.length).associate {
                        val it2 = items.item(it) as Element; it2.getAttribute("quantity") to unescape(it2.textContent)
                    }
                }
            }
        }
        return Table(strings, plurals)
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i++; sb.append(if (s[i] == 'n') '\n' else s[i])
            } else sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun names(cls: String): Map<Int, String> = Class.forName("com.notifyguard.app.R\$$cls").fields
        .filter { it.type == Int::class.javaPrimitiveType }.associate { it.getInt(null) to it.name }

    fun install(lang: String = "tr") {
        val t = load(lang)
        val sNames = names("string"); val pNames = names("plurals")
        Tx.resolver = object : Tx.Resolver {
            override fun string(id: Int, args: Array<out Any?>): String {
                val raw = t.strings[sNames.getValue(id)] ?: error("missing string ${sNames[id]}")
                return if (args.isEmpty()) raw.replace("%%", "%") else String.format(raw, *args)
            }
            override fun plural(id: Int, count: Int, args: Array<out Any?>): String {
                val m = t.plurals[pNames.getValue(id)] ?: error("missing plural ${pNames[id]}")
                val raw = if (lang != "tr" && count == 1) m["one"] ?: m.getValue("other") else m.getValue("other")
                return String.format(raw, *args)
            }
        }
    }
}
