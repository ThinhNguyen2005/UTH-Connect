package com.giathinh.uthconnect

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

class StringsParityTest {

    @Test
    fun resourceDirectoriesAndXmlEntriesAreValid() {
        assertTrue("Expected at least one XML file in values/", defaultLocale.xmlFileCount > 0)
        assertTrue("Expected at least one XML file in values-en/", englishLocale.xmlFileCount > 0)
        assertTrue("Expected at least one <string> in values/", defaultLocale.strings.isNotEmpty())
        assertTrue("Expected at least one <string> in values-en/", englishLocale.strings.isNotEmpty())
        assertTrue(
            "Malformed entries in values/: ${defaultLocale.malformedEntries}",
            defaultLocale.malformedEntries.isEmpty(),
        )
        assertTrue(
            "Malformed entries in values-en/: ${englishLocale.malformedEntries}",
            englishLocale.malformedEntries.isEmpty(),
        )
        assertTrue(
            "Unexpected translatable=\"false\" in values-en/: ${englishLocale.nonTranslatableKeys.sorted()}",
            englishLocale.nonTranslatableKeys.isEmpty(),
        )
    }

    @Test
    fun translatableStringsHaveExactParityAndNonBlankValues() {
        val requiredKeys = defaultLocale.translatableStringKeys
        val englishKeys = englishLocale.strings.keys

        val missingInEnglish = (requiredKeys - englishKeys).sorted()
        val extraInEnglish = (englishKeys - requiredKeys).sorted()
        val blankMismatches = (requiredKeys intersect englishKeys).sorted().mapNotNull { key ->
            val viBlank = resolveStringValue(defaultLocale, key).isBlank()
            val enBlank = resolveStringValue(englishLocale, key, fallback = defaultLocale).isBlank()
            if (viBlank != enBlank) "$key (valuesBlank=$viBlank, englishBlank=$enBlank)" else null
        }

        assertTrue("Keys in values/ missing in values-en/: $missingInEnglish", missingInEnglish.isEmpty())
        assertTrue("Extra or non-translatable keys in values-en/: $extraInEnglish", extraInEnglish.isEmpty())
        assertTrue("Blank-value mismatches between values/ and values-en/: $blankMismatches", blankMismatches.isEmpty())
    }

    @Test
    fun pluralsHaveExactParityValidQuantitiesAndMatchingSpecifiers() {
        val requiredKeys = defaultLocale.translatablePluralKeys
        val englishKeys = englishLocale.plurals.keys

        val missingInEnglish = (requiredKeys - englishKeys).sorted()
        val extraInEnglish = (englishKeys - requiredKeys).sorted()
        val itemIssues = validateSharedPlurals((requiredKeys intersect englishKeys).sorted())

        assertTrue("Plurals in values/ missing in values-en/: $missingInEnglish", missingInEnglish.isEmpty())
        assertTrue("Extra or non-translatable plurals in values-en/: $extraInEnglish", extraInEnglish.isEmpty())
        assertTrue("Plural item/specifier issues: $itemIssues", itemIssues.isEmpty())
    }

    @Test
    fun stringArraysHaveExactParityAndMatchingItemCounts() {
        val requiredKeys = defaultLocale.translatableArrayKeys
        val englishKeys = englishLocale.stringArrays.keys

        val missingInEnglish = (requiredKeys - englishKeys).sorted()
        val extraInEnglish = (englishKeys - requiredKeys).sorted()
        val countIssues = (requiredKeys intersect englishKeys).sorted().mapNotNull { key ->
            compareStringArray(key)
        }

        assertTrue("String-arrays in values/ missing in values-en/: $missingInEnglish", missingInEnglish.isEmpty())
        assertTrue("Extra or non-translatable string-arrays in values-en/: $extraInEnglish", extraInEnglish.isEmpty())
        assertTrue("String-array mismatches: $countIssues", countIssues.isEmpty())
    }

    @Test
    fun noDuplicateResourceKeysWithinEachLocale() {
        assertTrue(
            "Duplicate keys in values/: ${defaultLocale.duplicates.sorted()}",
            defaultLocale.duplicates.isEmpty(),
        )
        assertTrue(
            "Duplicate keys in values-en/: ${englishLocale.duplicates.sorted()}",
            englishLocale.duplicates.isEmpty(),
        )
    }

    @Test
    fun formatSpecifiersAndFormattedFlagMatchBetweenLocales() {
        val sharedKeys = (defaultLocale.translatableStringKeys intersect englishLocale.strings.keys).sorted()
        val mismatches = sharedKeys.mapNotNull { key -> compareStringFormatting(key) }
        assertTrue("Format specifier mismatches between values/ and values-en/: $mismatches", mismatches.isEmpty())
    }

    @Test
    fun dateTimeConversionPreservesSuffixCaseAndResolvesItemAliases() {
        val minuteSpec = extractFormatSignature("%1\$tM").byIndex
        val monthSpec = extractFormatSignature("%1\$tm").byIndex
        val upperMinuteSpec = extractFormatSignature("%1\$TM").byIndex
        val hourSpec = extractFormatSignature("%1\$tH").byIndex
        val shortMonthSpec = extractFormatSignature("%1\$th").byIndex

        assertTrue("Expected %tM and %tm to differ", minuteSpec != monthSpec)
        assertTrue("Expected %TM and %tM to share normalized tM conversion", upperMinuteSpec == minuteSpec)
        assertTrue("Expected %tH and %th to differ", hourSpec != shortMonthSpec)

        val sampleKey = defaultLocale.strings.keys.first()
        val resolvedFromAlias = resolveTextValue(englishLocale, "@string/$sampleKey", fallback = defaultLocale)
        assertTrue("Expected @string/ alias to resolve to non-alias text", !resolvedFromAlias.startsWith("@string/"))
    }

    private fun compareStringArray(key: String): String? {
        val viItems = defaultLocale.stringArrays.getValue(key).items
        val enItems = englishLocale.stringArrays.getValue(key).items
        val blankDiffs = if (viItems.size == enItems.size) {
            viItems.indices.filter { index ->
                val viBlank = resolveTextValue(defaultLocale, viItems[index]).isBlank()
                val enBlank = resolveTextValue(englishLocale, enItems[index], fallback = defaultLocale).isBlank()
                viBlank != enBlank
            }
        } else {
            emptyList()
        }
        return when {
            viItems.size != enItems.size -> "$key (values=${viItems.size} vs values-en=${enItems.size})"
            blankDiffs.isNotEmpty() -> "$key blank-item mismatch at indices $blankDiffs"
            else -> null
        }
    }

    private fun compareStringFormatting(key: String): String? {
        val viEntry = defaultLocale.strings.getValue(key)
        val enEntry = englishLocale.strings.getValue(key)
        return when {
            viEntry.formatted != enEntry.formatted ->
                "$key (formatted mismatch: values=${viEntry.formatted} vs values-en=${enEntry.formatted})"

            !viEntry.formatted -> null

            else -> compareFormatSignatures(
                key = key,
                viSpec = extractFormatSignature(resolveStringValue(defaultLocale, key)),
                enSpec = extractFormatSignature(resolveStringValue(englishLocale, key, fallback = defaultLocale)),
            )
        }
    }

    private fun compareFormatSignatures(
        key: String,
        viSpec: FormatSignature,
        enSpec: FormatSignature,
    ): String? = when {
        viSpec.conflicts.isNotEmpty() -> "$key (conflicting specifiers in values/: ${viSpec.conflicts})"
        enSpec.conflicts.isNotEmpty() -> "$key (conflicting specifiers in values-en/: ${enSpec.conflicts})"
        viSpec.byIndex != enSpec.byIndex -> "$key (values=${viSpec.byIndex} vs values-en=${enSpec.byIndex})"
        else -> null
    }

    private fun validateSharedPlurals(sharedKeys: List<String>): List<String> = sharedKeys.flatMap { key ->
        val viPlural = defaultLocale.plurals.getValue(key)
        val enPlural = englishLocale.plurals.getValue(key)
        buildList {
            if ("other" !in viPlural.items) add("$key missing quantity=\"other\" in values/")
            if ("other" !in enPlural.items) add("$key missing quantity=\"other\" in values-en/")
            if ("one" !in enPlural.items) add("$key missing quantity=\"one\" in values-en/")
            addAll(checkBlankPluralItems(key, "values/", viPlural.items, defaultLocale))
            addAll(checkBlankPluralItems(key, "values-en/", enPlural.items, englishLocale, fallback = defaultLocale))
            addAll(checkPluralSpecifiers(key, viPlural.items, enPlural.items))
        }
    }

    private fun checkBlankPluralItems(
        key: String,
        localeLabel: String,
        items: Map<String, String>,
        locale: LocaleResources,
        fallback: LocaleResources? = null,
    ): List<String> = items
        .filterValues { value -> resolveTextValue(locale, value, fallback).isBlank() }
        .keys
        .map { qty -> "$key[$qty] is blank in $localeLabel" }

    private fun checkPluralSpecifiers(
        key: String,
        viItems: Map<String, String>,
        enItems: Map<String, String>,
    ): List<String> {
        val rawReference = viItems["other"] ?: return emptyList()
        val expected = extractFormatSignature(resolveTextValue(defaultLocale, rawReference))
        val allToCheck = viItems.map { ("values/" to it.key) to resolveTextValue(defaultLocale, it.value) } +
            enItems.map { ("values-en/" to it.key) to resolveTextValue(englishLocale, it.value, defaultLocale) }
        return allToCheck.mapNotNull { (locQty, text) ->
            validatePluralItemSpecifier(key, locQty.first, locQty.second, text, expected)
        }
    }

    private fun validatePluralItemSpecifier(
        key: String,
        locale: String,
        quantity: String,
        text: String,
        expected: FormatSignature,
    ): String? {
        val actual = extractFormatSignature(text)
        val specifiersCompatible = if (quantity == "other") {
            actual.byIndex == expected.byIndex
        } else {
            actual.byIndex.all { (index, conversion) -> expected.byIndex[index] == conversion }
        }
        return when {
            actual.conflicts.isNotEmpty() -> "$key[$locale$quantity] conflicts=${actual.conflicts}"
            !specifiersCompatible -> "$key[$locale$quantity] (${actual.byIndex} vs values/other=${expected.byIndex})"
            else -> null
        }
    }

    private fun resolveStringValue(
        locale: LocaleResources,
        key: String,
        fallback: LocaleResources? = null,
    ): String {
        val raw = locale.strings[key]?.value ?: fallback?.strings?.get(key)?.value.orEmpty()
        return resolveTextValue(locale, raw, fallback)
    }

    private fun resolveTextValue(
        locale: LocaleResources,
        raw: String,
        fallback: LocaleResources? = null,
        depth: Int = 0,
    ): String {
        val trimmed = raw.trim()
        if (depth >= MAX_ALIAS_DEPTH || !trimmed.startsWith(STRING_ALIAS_PREFIX)) return raw
        val targetKey = trimmed.removePrefix(STRING_ALIAS_PREFIX).trim()
        val targetRaw = locale.strings[targetKey]?.value ?: fallback?.strings?.get(targetKey)?.value
        return if (targetRaw != null) resolveTextValue(locale, targetRaw, fallback, depth + 1) else raw
    }

    private fun extractFormatSignature(raw: String): FormatSignature {
        val stripped = raw.replace("%%", "")
        val byIndex = linkedMapOf<Int, String>()
        val conflicts = mutableListOf<String>()
        var implicitIndex = 1

        FORMAT_SPECIFIER_REGEX.findAll(stripped).forEach { match ->
            val explicitIdx = match.groupValues[1].toIntOrNull()
            val argIndex = explicitIdx ?: implicitIndex++
            val rawConversion = match.groupValues[2]
            val conversion = if (rawConversion.startsWith("t", ignoreCase = true) && rawConversion.length > 1) {
                "t${rawConversion[1]}"
            } else {
                rawConversion.lowercase()
            }
            val existing = byIndex[argIndex]
            if (existing != null && existing != conversion) {
                conflicts.add("arg#$argIndex:$existing!=$conversion")
            } else {
                byIndex[argIndex] = conversion
            }
        }
        return FormatSignature(byIndex = byIndex, conflicts = conflicts)
    }

    private data class StringEntry(
        val value: String,
        val translatable: Boolean,
        val formatted: Boolean,
    )

    private data class PluralEntry(
        val translatable: Boolean,
        val items: Map<String, String>,
    )

    private data class StringArrayEntry(
        val translatable: Boolean,
        val items: List<String>,
    )

    private data class FormatSignature(
        val byIndex: Map<Int, String>,
        val conflicts: List<String>,
    )

    private data class LocaleResources(
        val xmlFileCount: Int,
        val strings: Map<String, StringEntry>,
        val plurals: Map<String, PluralEntry>,
        val stringArrays: Map<String, StringArrayEntry>,
        val duplicates: Set<String>,
        val malformedEntries: List<String>,
        val nonTranslatableKeys: Set<String>,
    ) {
        val translatableStringKeys: Set<String>
            get() = strings.filterValues { it.translatable }.keys
        val translatablePluralKeys: Set<String>
            get() = plurals.filterValues { it.translatable }.keys
        val translatableArrayKeys: Set<String>
            get() = stringArrays.filterValues { it.translatable }.keys
    }

    private class LocaleAccumulator {
        val strings = linkedMapOf<String, StringEntry>()
        val plurals = linkedMapOf<String, PluralEntry>()
        val stringArrays = linkedMapOf<String, StringArrayEntry>()
        val duplicates = linkedSetOf<String>()
        val malformedEntries = mutableListOf<String>()
        val nonTranslatableKeys = linkedSetOf<String>()

        fun build(xmlFileCount: Int): LocaleResources = LocaleResources(
            xmlFileCount = xmlFileCount,
            strings = strings,
            plurals = plurals,
            stringArrays = stringArrays,
            duplicates = duplicates,
            malformedEntries = malformedEntries,
            nonTranslatableKeys = nonTranslatableKeys,
        )
    }

    private companion object {
        const val MAX_ALIAS_DEPTH = 4
        const val STRING_ALIAS_PREFIX = "@string/"
        val VALID_PLURAL_QUANTITIES = setOf("zero", "one", "two", "few", "many", "other")
        val TRACKED_TAGS = setOf("string", "plurals", "string-array")

        val FORMAT_SPECIFIER_REGEX = Regex(
            """%(?:(\d+)\$)?[-#+0,(]*(?:\d+)?(?:\.\d+)?([tT][a-zA-Z]|[sSdDfFxXeEgGaAcCbBhHo])""",
        )

        val defaultLocale: LocaleResources by lazy { parseLocaleResources(resolveResDir("values")) }
        val englishLocale: LocaleResources by lazy { parseLocaleResources(resolveResDir("values-en")) }

        fun resolveResDir(folderName: String): File {
            val candidates = listOf(File("src/main/res/$folderName"), File("app/src/main/res/$folderName"))
            val resolved = candidates.firstOrNull { it.isDirectory }
            assertTrue(
                "Could not locate Android resource directory $folderName from ${File(".").absolutePath}",
                resolved != null,
            )
            return checkNotNull(resolved)
        }

        fun parseLocaleResources(localeDir: File): LocaleResources {
            val builder = createSecureXmlBuilder()
            val xmlFiles = localeDir.listFiles { file ->
                file.isFile && file.extension.equals("xml", ignoreCase = true)
            }?.sortedBy { it.name }.orEmpty()

            val acc = LocaleAccumulator()
            xmlFiles.forEach { file -> parseXmlFile(builder, file, acc) }
            return acc.build(xmlFiles.size)
        }

        fun createSecureXmlBuilder(): DocumentBuilder = DocumentBuilderFactory.newInstance().apply {
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()

        fun parseXmlFile(builder: DocumentBuilder, xmlFile: File, acc: LocaleAccumulator) {
            val root = builder.parse(xmlFile).documentElement ?: return
            if (root.tagName != "resources") return
            root.childNodes.toElements().forEach { element -> recordElement(element, xmlFile.name, acc) }
        }

        fun recordElement(element: Element, fileName: String, acc: LocaleAccumulator) {
            val tag = element.tagName
            if (tag !in TRACKED_TAGS) return
            val key = element.getAttribute("name").trim()
            if (key.isEmpty()) {
                acc.malformedEntries.add("$fileName:<$tag> missing name")
                return
            }
            val translatable = !element.getAttribute("translatable").equals("false", ignoreCase = true)
            if (!translatable) acc.nonTranslatableKeys.add("$tag:$key")

            when (tag) {
                "string" -> recordString(key, element, translatable, acc)
                "plurals" -> recordPlurals(key, element, translatable, fileName, acc)
                "string-array" -> recordStringArray(key, element, translatable, acc)
            }
        }

        fun recordString(key: String, element: Element, translatable: Boolean, acc: LocaleAccumulator) {
            val formatted = !element.getAttribute("formatted").equals("false", ignoreCase = true)
            val entry = StringEntry(element.textContent.orEmpty(), translatable, formatted)
            if (acc.strings.putIfAbsent(key, entry) != null) {
                acc.duplicates.add("string:$key")
            }
        }

        fun recordPlurals(
            key: String,
            element: Element,
            translatable: Boolean,
            fileName: String,
            acc: LocaleAccumulator,
        ) {
            val items = linkedMapOf<String, String>()
            element.childNodes.toElements()
                .filter { it.tagName == "item" }
                .forEach { item -> recordPluralItem(key, item, fileName, items, acc) }
            if (acc.plurals.putIfAbsent(key, PluralEntry(translatable, items)) != null) {
                acc.duplicates.add("plurals:$key")
            }
        }

        fun recordPluralItem(
            key: String,
            item: Element,
            fileName: String,
            items: MutableMap<String, String>,
            acc: LocaleAccumulator,
        ) {
            val quantity = item.getAttribute("quantity").trim()
            when {
                quantity !in VALID_PLURAL_QUANTITIES ->
                    acc.malformedEntries.add("$fileName:plurals/$key invalid quantity=\"$quantity\"")

                items.putIfAbsent(quantity, item.textContent.orEmpty()) != null ->
                    acc.duplicates.add("plurals:$key[$quantity]")
            }
        }

        fun recordStringArray(key: String, element: Element, translatable: Boolean, acc: LocaleAccumulator) {
            val items = element.childNodes.toElements()
                .filter { it.tagName == "item" }
                .map { it.textContent.orEmpty() }
            if (acc.stringArrays.putIfAbsent(key, StringArrayEntry(translatable, items)) != null) {
                acc.duplicates.add("string-array:$key")
            }
        }

        fun NodeList.toElements(): List<Element> = (0 until length).mapNotNull { index -> item(index) as? Element }
    }
}
