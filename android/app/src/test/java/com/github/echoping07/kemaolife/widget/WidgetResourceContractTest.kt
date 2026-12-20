package com.github.echoping07.kemaolife.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class WidgetResourceContractTest {
    private val mainDir = File("src/main")
    private val androidNamespace = "http://schemas.android.com/apk/res/android"

    @Test
    fun `timetable receivers use standard Android widget metadata`() {
        val manifest = parseXml(File(mainDir, "AndroidManifest.xml"))
        val receivers = manifest.getElementsByTagName("receiver")
        var timetableReceiverCount = 0

        for (index in 0 until receivers.length) {
            val receiver = receivers.item(index) as Element
            val name = receiver.attribute("name")
            if (name !in
                setOf(
                    ".widget.TodayTimetableWidgetProvider",
                    ".widget.NextClassWidgetProvider",
                    ".widget.UpcomingTimetableWidgetProvider",
                )
            ) {
                continue
            }
            timetableReceiverCount++
            val metadataNames =
                receiver.getElementsByTagName("meta-data").let { metadata ->
                    (0 until metadata.length).map { (metadata.item(it) as Element).attribute("name") }
                }
            assertFalse(
                "$name must not opt into MIUI's non-resizable widget presentation",
                "miuiWidget" in metadataNames,
            )
        }
        assertEquals(3, timetableReceiverCount)
    }

    @Test
    fun `today and upcoming widgets declare minimum cells without maximum cells`() {
        assertResizableWidget(
            resourceName = "widget_today_timetable_info.xml",
            minWidth = "180dp",
            minResizeWidth = "110dp",
            minHeight = "110dp",
            minResizeHeight = "110dp",
            targetCellWidth = "3",
            targetCellHeight = "2",
        )
        assertResizableWidget(
            resourceName = "widget_upcoming_timetable_info.xml",
            minWidth = "180dp",
            minResizeWidth = "110dp",
            minHeight = "180dp",
            minResizeHeight = "180dp",
            targetCellWidth = "4",
            targetCellHeight = "3",
        )
    }

    @Test
    fun `next class widget is fixed at one by two cells`() {
        val provider = parseXml(File(mainDir, "res/xml/widget_next_class_info.xml")).documentElement
        assertEquals("none", provider.attribute("resizeMode"))
        assertEquals("110dp", provider.attribute("minWidth"))
        assertEquals("110dp", provider.attribute("minResizeWidth"))
        assertEquals("40dp", provider.attribute("minHeight"))
        assertEquals("40dp", provider.attribute("minResizeHeight"))
        assertEquals("2", provider.attribute("targetCellWidth"))
        assertEquals("1", provider.attribute("targetCellHeight"))
    }

    @Test
    fun `light widget colors use neutral grey canvas and bright subcards`() {
        for (path in listOf("res/values/colors.xml", "res/values-v31/colors.xml")) {
            val colors = colorMap(File(mainDir, path))
            assertEquals("$path widget_surface", "#F6F6F6", colors["widget_surface"])
            assertEquals("$path widget_subcard_surface", "#FFFFFF", colors["widget_subcard_surface"])
            assertEquals("$path widget_bar_muted", "#D1D1D1", colors["widget_bar_muted"])
            assertEquals("$path widget_text_primary", "#1B1B1B", colors["widget_text_primary"])
            assertEquals("$path widget_text_secondary", "#474747", colors["widget_text_secondary"])
            assertEquals("$path widget_text_muted", "#777777", colors["widget_text_muted"])
        }
    }

    private fun colorMap(file: File): Map<String, String> {
        val nodes = parseXml(file).getElementsByTagName("color")
        return buildMap {
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as Element
                put(element.getAttribute("name"), element.textContent.trim())
            }
        }
    }

    private fun assertResizableWidget(
        resourceName: String,
        minWidth: String,
        minResizeWidth: String,
        minHeight: String,
        minResizeHeight: String,
        targetCellWidth: String,
        targetCellHeight: String,
    ) {
        val provider = parseXml(File(mainDir, "res/xml/$resourceName")).documentElement
        assertEquals("horizontal|vertical", provider.attribute("resizeMode"))
        assertEquals(minWidth, provider.attribute("minWidth"))
        assertEquals(minResizeWidth, provider.attribute("minResizeWidth"))
        assertEquals(minHeight, provider.attribute("minHeight"))
        assertEquals(minResizeHeight, provider.attribute("minResizeHeight"))
        assertEquals(targetCellWidth, provider.attribute("targetCellWidth"))
        assertEquals(targetCellHeight, provider.attribute("targetCellHeight"))
        assertFalse(provider.hasAttributeNS(androidNamespace, "maxResizeWidth"))
        assertFalse(provider.hasAttributeNS(androidNamespace, "maxResizeHeight"))
    }

    private fun parseXml(file: File) =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(file)

    private fun Element.attribute(name: String): String = getAttributeNS(androidNamespace, name)
}
