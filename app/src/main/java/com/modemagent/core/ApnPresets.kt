package com.modemagent.core

/**
 * Built-in Indonesian operator APN templates. Values are editable in the UI before
 * saving; tests validate each template passes [Apn.validate].
 */
data class ApnPreset(
    val operator: String,
    val numeric: String,
    val name: String,
    val apn: String,
    val type: String = Apn.DEFAULT_TYPE,
    val protocol: String = Apn.DEFAULT_PROTOCOL,
    val roamingProtocol: String = Apn.DEFAULT_PROTOCOL,
    val user: String = "",
    val password: String = ""
) {
    fun toApn(): Apn = Apn(
        name = name,
        apn = apn,
        numeric = numeric,
        mcc = numeric.take(3),
        mnc = numeric.drop(3),
        type = type,
        protocol = protocol,
        roamingProtocol = roamingProtocol,
        user = user,
        password = password
    )
}

object ApnPresets {
    val ALL: List<ApnPreset> = listOf(
        ApnPreset("Telkomsel", "51010", "Telkomsel Internet", "internet"),
        ApnPreset("Indosat Ooredoo", "51001", "Indosat Internet", "indosatgprs"),
        ApnPreset("XL Axiata", "51011", "XL Internet", "internet"),
        ApnPreset("Axis", "51008", "Axis Internet", "internet"),
        ApnPreset("Tri (3)", "51089", "Tri Internet", "3gprs"),
        ApnPreset("Smartfren", "51009", "Smartfren Internet", "smartfren"),
        ApnPreset("Smartfren", "51099", "Smartfren Internet", "smartfren")
    )

    fun forNumeric(numeric: String): List<ApnPreset> {
        val n = numeric.trim()
        if (n.isEmpty()) return emptyList()
        return ALL.filter { it.numeric == n }
    }

    fun operatorOf(numeric: String): String = forNumeric(numeric).firstOrNull()?.operator ?: ""

    fun operators(): List<String> = ALL.map { it.operator }.distinct()
}
