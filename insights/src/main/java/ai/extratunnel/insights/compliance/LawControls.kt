// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.compliance

import ai.extratunnel.insights.model.CheckIds as C

/*
 * Which device checks speak to which security expectation of each law.
 *
 * This is device readiness for each law's security expectations, not legal compliance: a phone
 * cannot make an organisation compliant. Citations are kept at article / section level and only
 * where the provision is clearly about the control; otherwise the law's name alone is given.
 */

/** One expectation of a law, and the checks that show this device meets it. */
data class LawControl(
    val title: String,
    val citation: String,
    val checkIds: List<String>,
)

/**
 * A law (or standard) and where it lives on the map.
 * [flag] is a flag key (ISO alpha-2, "eu", or "global"); [lat]/[lon] anchor the pin; [pinDx]/[pinDy]
 * nudge the pin in dp so pins that share a region do not overlap (a hairline joins pin and anchor).
 */
data class Law(
    val id: String,
    val name: String,
    val shortName: String,
    val jurisdiction: String,
    val flag: String,
    val lat: Double,
    val lon: Double,
    val controls: List<LawControl>,
    val pinDx: Float = 0f,
    val pinDy: Float = 0f,
    /** Laws and standards with no single home are drawn in the ocean with a globe badge. */
    val global: Boolean = false,
)

object LawControls {

    private val encryptionAndLock = listOf(C.ENCRYPTION, C.SCREEN_LOCK)
    private val platformIntegrity = listOf(C.NO_ROOT, C.BOOTLOADER_LOCKED)
    private val transit = listOf(C.WIFI_SECURE, C.TLS_NOT_INTERCEPTED, C.PRIVATE_DNS)
    private val malware = listOf(C.PLAY_PROTECT, C.UNKNOWN_SOURCES_OFF, C.NO_RISKY_APPS)

    val all: List<Law> = listOf(
        Law("gdpr", "General Data Protection Regulation", "GDPR", "European Union", "eu", 50.85, 4.35, listOf(
            LawControl("Encryption and access control", "GDPR Art. 32(1)(a)", encryptionAndLock),
            LawControl("Integrity of the system", "GDPR Art. 32(1)(b)", platformIntegrity + C.PATCH_RECENT),
            LawControl("Secure transmission", "GDPR Art. 32", transit),
            LawControl("Data minimisation", "GDPR Art. 5(1)(c)", listOf(C.AI_SHIELD_ON)),
            LawControl("Protection by design", "GDPR Art. 25", listOf(C.NO_SCREEN_SHARE_RUNNING, C.NOTIF_GUARD_ON)),
            LawControl("Transfers outside the EU", "GDPR Ch. V (Art. 44-49)", listOf(C.AI_SHIELD_ON, C.DNS_SHIELD_ON)),
            LawControl("Breach awareness", "GDPR Art. 33-34", listOf(C.BREACH_CLEAR)),
        ), pinDx = 14f, pinDy = -52f),
        Law("eu_ai_act", "EU Artificial Intelligence Act", "EU AI Act", "European Union", "eu", 48.58, 7.75, listOf(
            LawControl("Data going into AI is controlled", "EU AI Act Art. 26", listOf(C.AI_SHIELD_ON)),
            LawControl("Cybersecurity of the endpoint", "EU AI Act Art. 15", listOf(C.PATCH_RECENT, C.TLS_NOT_INTERCEPTED)),
            LawControl("No silent screen capture", "EU AI Act", listOf(C.NO_SCREEN_SHARE_RUNNING)),
        ), pinDx = 46f, pinDy = -26f),
        Law("uk_gdpr", "UK General Data Protection Regulation", "UK GDPR", "United Kingdom", "gb", 51.5, -0.12, listOf(
            LawControl("Encryption and access control", "UK GDPR Art. 32", encryptionAndLock),
            LawControl("Integrity and confidentiality", "UK GDPR Art. 5(1)(f)", platformIntegrity + C.PATCH_RECENT),
            LawControl("Secure transmission", "UK GDPR Art. 32", transit),
            LawControl("Data minimisation", "UK GDPR Art. 5(1)(c)", listOf(C.AI_SHIELD_ON)),
            LawControl("International transfers", "UK GDPR Ch. V", listOf(C.AI_SHIELD_ON)),
        ), pinDx = -20f, pinDy = -50f),
        Law("ccpa", "California Consumer Privacy Act, as amended by CPRA", "CCPA / CPRA", "California", "us-ca", 36.7, -119.4, listOf(
            LawControl("Reasonable security", "Cal. Civ. Code 1798.100(e)", encryptionAndLock + C.PATCH_RECENT),
            LawControl("Breach exposure", "Cal. Civ. Code 1798.150", listOf(C.BREACH_CLEAR, C.PASSWORD_SAFE)),
            LawControl("Collect only what is needed", "Cal. Civ. Code 1798.100(c)", listOf(C.AI_SHIELD_ON)),
            LawControl("Malware protection", "CCPA / CPRA", malware),
        ), pinDx = 14f, pinDy = 30f),
        Law("hipaa", "HIPAA Security Rule", "HIPAA", "United States", "us", 38.9, -77.0, listOf(
            LawControl("Encryption at rest", "45 CFR 164.312(a)(2)(iv)", listOf(C.ENCRYPTION)),
            LawControl("Automatic logoff", "45 CFR 164.312(a)(2)(iii)", listOf(C.SCREEN_LOCK)),
            LawControl("Transmission security", "45 CFR 164.312(e)(1)", transit),
            LawControl("Integrity", "45 CFR 164.312(c)(1)", platformIntegrity),
            LawControl("Protection from malicious software", "45 CFR 164.308(a)(5)(ii)(B)", malware),
            LawControl("Risk management (patching)", "45 CFR 164.308(a)(1)(ii)(B)", listOf(C.PATCH_RECENT)),
            LawControl("Minimum necessary", "45 CFR 164.502(b)", listOf(C.AI_SHIELD_ON)),
        ), pinDx = 10f, pinDy = 34f),
        Law("glba", "Gramm-Leach-Bliley Act Safeguards Rule", "GLBA", "United States", "us", 40.7, -74.0, listOf(
            LawControl("Access controls", "16 CFR 314.4(c)(1)", listOf(C.SCREEN_LOCK, C.PASSWORD_SAFE)),
            LawControl("Encryption in transit and at rest", "16 CFR 314.4(c)(3)", listOf(C.ENCRYPTION, C.TLS_NOT_INTERCEPTED, C.WIFI_SECURE)),
            LawControl("Monitoring and testing", "16 CFR 314.4(d)", listOf(C.PATCH_RECENT, C.NO_OPEN_PORTS)),
            LawControl("Customer data kept in-house", "GLBA Safeguards Rule", listOf(C.AI_SHIELD_ON)),
        ), pinDx = 46f, pinDy = -12f),
        Law("pipeda", "Personal Information Protection and Electronic Documents Act", "PIPEDA", "Canada", "ca", 45.4, -75.7, listOf(
            LawControl("Technological safeguards", "PIPEDA Sch. 1, Principle 4.7", encryptionAndLock + C.PATCH_RECENT),
            LawControl("Limiting collection", "PIPEDA Sch. 1, Principle 4.4", listOf(C.AI_SHIELD_ON)),
            LawControl("Safeguards in transit", "PIPEDA Sch. 1, Principle 4.7", transit),
            LawControl("Breaches of safeguards", "PIPEDA s. 10.1", listOf(C.BREACH_CLEAR)),
        ), pinDx = -8f, pinDy = -42f),
        Law("lgpd", "Lei Geral de Proteção de Dados", "LGPD", "Brazil", "br", -15.8, -47.9, listOf(
            LawControl("Security measures", "LGPD Art. 46", encryptionAndLock + platformIntegrity),
            LawControl("Necessity (minimisation)", "LGPD Art. 6, III", listOf(C.AI_SHIELD_ON)),
            LawControl("International transfer", "LGPD Art. 33", listOf(C.AI_SHIELD_ON)),
            LawControl("Incident readiness", "LGPD Art. 48", listOf(C.BREACH_CLEAR)),
        ), pinDx = 0f, pinDy = 10f),
        Law("pdpl_uae", "UAE Personal Data Protection Law", "PDPL", "United Arab Emirates", "ae", 24.45, 54.4, listOf(
            LawControl("Security of personal data", "UAE PDPL", encryptionAndLock + C.PATCH_RECENT),
            LawControl("Cross-border transfer", "UAE PDPL", listOf(C.AI_SHIELD_ON)),
            LawControl("Breach awareness", "UAE PDPL", listOf(C.BREACH_CLEAR)),
        ), pinDx = -14f, pinDy = 18f),
        Law("dpdp", "Digital Personal Data Protection Act, 2023", "DPDP Act", "India", "in", 28.6, 77.2, listOf(
            LawControl("Reasonable security safeguards", "DPDP Act s. 8(5)", encryptionAndLock + platformIntegrity),
            LawControl("Breach intimation", "DPDP Act s. 8(6)", listOf(C.BREACH_CLEAR)),
            LawControl("Transfer outside India", "DPDP Act s. 16", listOf(C.AI_SHIELD_ON)),
            LawControl("Malware protection", "DPDP Act s. 8(5)", malware),
        )),
        Law("pipl", "Personal Information Protection Law", "PIPL", "China", "cn", 39.9, 116.4, listOf(
            LawControl("Encryption and security measures", "PIPL Art. 51", encryptionAndLock + C.PATCH_RECENT),
            LawControl("Minimum scope", "PIPL Art. 6", listOf(C.AI_SHIELD_ON)),
            LawControl("Cross-border provision", "PIPL Art. 38", listOf(C.AI_SHIELD_ON, C.DNS_SHIELD_ON)),
            LawControl("Incident remediation", "PIPL Art. 57", listOf(C.BREACH_CLEAR)),
        ), pinDx = -10f, pinDy = -8f),
        Law("pdpa_sg", "Personal Data Protection Act 2012", "PDPA", "Singapore", "sg", 1.35, 103.8, listOf(
            LawControl("Protection obligation", "PDPA s. 24", encryptionAndLock + transit),
            LawControl("Transfer limitation", "PDPA s. 26", listOf(C.AI_SHIELD_ON)),
            LawControl("Breach awareness", "PDPA Part 6A", listOf(C.BREACH_CLEAR)),
        ), pinDx = 0f, pinDy = 16f),
        Law("appi", "Act on the Protection of Personal Information", "APPI", "Japan", "jp", 35.7, 139.7, listOf(
            LawControl("Security control measures", "APPI", encryptionAndLock + platformIntegrity),
            LawControl("Transfer to third parties abroad", "APPI", listOf(C.AI_SHIELD_ON)),
            LawControl("Leak readiness", "APPI", listOf(C.BREACH_CLEAR, C.PASSWORD_SAFE)),
        ), pinDx = 0f, pinDy = 22f),
        Law("au_privacy", "Privacy Act 1988 (Australian Privacy Principles)", "Privacy Act / APPs", "Australia", "au", -35.3, 149.1, listOf(
            LawControl("Security of personal information", "APP 11", encryptionAndLock + C.PATCH_RECENT),
            LawControl("Cross-border disclosure", "APP 8", listOf(C.AI_SHIELD_ON)),
            LawControl("Collect only what is needed", "APP 3", listOf(C.AI_SHIELD_ON)),
            LawControl("Notifiable data breaches", "Privacy Act Part IIIC", listOf(C.BREACH_CLEAR)),
        ), pinDx = -30f, pinDy = 0f),
        Law("pci_dss", "Payment Card Industry Data Security Standard v4.0", "PCI DSS", "Global (card payments)", "global-card", 12.0, -28.0, listOf(
            LawControl("Network security controls", "PCI DSS Req. 1", listOf(C.FIREWALL_ON, C.NO_OPEN_PORTS)),
            LawControl("Secure configuration", "PCI DSS Req. 2", listOf(C.USB_DEBUG_OFF, C.DEV_OPTIONS_OFF)),
            LawControl("Strong cryptography in transit", "PCI DSS Req. 4", listOf(C.TLS_NOT_INTERCEPTED, C.WIFI_SECURE)),
            LawControl("Anti-malware", "PCI DSS Req. 5", malware),
            LawControl("Security patches", "PCI DSS Req. 6", listOf(C.PATCH_RECENT)),
            LawControl("Identify and authenticate", "PCI DSS Req. 8", listOf(C.SCREEN_LOCK, C.PASSWORD_SAFE)),
            LawControl("Test networks regularly", "PCI DSS Req. 11", listOf(C.LAN_NO_UNKNOWN)),
        ), global = true),
        Law("soc2_iso", "SOC 2 and ISO/IEC 27001:2022", "SOC 2 / ISO 27001", "Global (audit frameworks)", "global", -38.0, -12.0, listOf(
            LawControl("User endpoint devices", "ISO 27001 A.8.1 / SOC 2 CC6.1", encryptionAndLock),
            LawControl("Technical vulnerabilities", "ISO 27001 A.8.8 / SOC 2 CC7.1", listOf(C.PATCH_RECENT, C.NO_OPEN_PORTS)),
            LawControl("Protection against malware", "ISO 27001 A.8.7 / SOC 2 CC6.8", malware),
            LawControl("Networks security", "ISO 27001 A.8.20 / SOC 2 CC6.7", listOf(C.FIREWALL_ON, C.TLS_NOT_INTERCEPTED)),
            LawControl("Data leakage prevention", "ISO 27001 A.8.12", listOf(C.AI_SHIELD_ON, C.NO_SCREEN_SHARE_RUNNING)),
        ), global = true),
    )

    private val byId = all.associateBy { it.id }

    operator fun get(id: String): Law? = byId[id]
}
