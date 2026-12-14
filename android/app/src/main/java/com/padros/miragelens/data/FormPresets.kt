package com.padros.miragelens.data

import java.net.Inet4Address
import java.net.NetworkInterface

enum class FormPreset(val id: String, val label: String, val schemaJson: String?) {
    NONE(
        id = "none",
        label = "Standart",
        schemaJson = null
    ),
    ITEM_CARD(
        id = "item_card",
        label = "Eşya Kartı",
        schemaJson = """{"category":{"enum":["electronics","tool","furniture","container","document","clothing","other"]},"material":{"enum":["metal","wood","plastic","glass","ceramic","fabric","paper","other"]},"condition":{"enum":["new","used","worn","damaged"]}}"""
    ),
    DOCUMENT_LABEL(
        id = "document",
        label = "Belge / Etiket",
        schemaJson = """{"doc_type":{"enum":["receipt","label","book","sign","screen","id_card","other"]},"has_price":{"enum":["yes","no"]},"language":{"enum":["tr","en","mixed","other"]}}"""
    ),
    ARTIFACT_CATALOG(
        id = "artifact",
        label = "Buluntu / Katalog",
        schemaJson = """{"artifact_type":{"enum":["pottery","coin","stone","metalwork","bone","inscription","modern","other"]},"material":{"enum":["clay","stone","bronze","iron","silver","gold","glass","other"]},"intact":{"enum":["complete","fragment","damaged"]},"has_inscription":{"enum":["yes","no"]}}"""
    ),
    CUSTOM(
        id = "custom",
        label = "Özel JSON",
        schemaJson = """{"category":{"enum":["indoor","outdoor","object"]}}"""
    );
}

object NetworkHelpers {
    fun getLocalIpv4Address(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank()) return host
                    }
                }
            }
            "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
}
