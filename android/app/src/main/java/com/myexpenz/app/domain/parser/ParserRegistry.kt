package com.myexpenz.app.domain.parser

import com.myexpenz.app.domain.model.PaymentSource

/**
 * Single entry point enforcing the allowlist (built-in verified payment/banking
 * directory + user-added custom apps) before dispatching to the right parser.
 */
class ParserRegistry(
    parsers: List<PaymentNotificationParser> = defaultParsers(),
) {
    private val parserMap: Map<String, PaymentNotificationParser> =
        parsers.associateBy { it.source.packageName }

    private val genericParser = GenericPaymentParser()

    fun isBuiltInAllowlisted(packageName: String): Boolean =
        PaymentSource.fromPackage(packageName) != null

    fun isAllowed(packageName: String, customPackages: Set<String> = emptySet()): Boolean =
        isBuiltInAllowlisted(packageName) || packageName in customPackages

    fun parseIfAllowed(
        snapshot: RawNotificationSnapshot,
        enabledSources: Set<PaymentSource>,
        enabledCustomPackages: Set<String> = emptySet(),
    ): ParseResult {
        val builtIn = PaymentSource.fromPackage(snapshot.packageName)

        if (builtIn != null) {
            if (builtIn !in enabledSources) {
                return ParseResult.Ignored("source_disabled_by_user")
            }
            val parser = parserMap[builtIn.packageName] ?: GenericPaymentParser(builtIn)
            return try {
                parser.parse(snapshot)
            } catch (_: Exception) {
                ParseResult.Ignored("parser_exception")
            }
        }

        if (snapshot.packageName in enabledCustomPackages) {
            return try {
                genericParser.parse(snapshot)
            } catch (_: Exception) {
                ParseResult.Ignored("parser_exception")
            }
        }

        return ParseResult.Ignored("package_not_allowlisted")
    }

    companion object {
        fun defaultParsers(): List<PaymentNotificationParser> = listOf(
            GooglePayParser(),
            PhonePeParser(),
            PaytmParser(),
            CredParser(),
            WhatsAppPayParser(),
        )
    }
}
