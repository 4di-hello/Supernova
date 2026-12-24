package com.supernova.launcher.data

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

// What leaves the phone through Android's own backup: the layout store, and
// into the cloud only end-to-end encrypted.
class BackupRulesTest {

    private val xml = listOf(File("src/main/res/xml"), File("app/src/main/res/xml")).first { it.isDirectory }

    private fun root(name: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(xml, name)).documentElement

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun cloudBackupNeedsEncryption() {
        val cloud = root("data_extraction_rules.xml").children("cloud-backup").single()
        assertEquals("true", cloud.getAttribute("disableIfNoEncryptionCapabilities"))
        assertEquals(
            listOf("datastore/supernova_store.preferences_pb"),
            cloud.children("include").map { it.getAttribute("path") }
        )
    }

    @Test
    fun olderAndroidVersionsNeedEncryptionToo() {
        val includes = root("backup_rules.xml").children("include")
        assertEquals(listOf("datastore/supernova_store.preferences_pb"), includes.map { it.getAttribute("path") })
        includes.forEach { assertEquals("clientSideEncryption", it.getAttribute("requireFlags")) }
    }
}
