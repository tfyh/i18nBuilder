/**
 * tools-for-your-hobby
 * https://www.tfyh.org
 * Copyright  2023-2027  Martin Glade
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 * https://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

package org.tfyh.i18nBuilder

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.String

/**
 * An i18n translation set is the original String (defaultLanguage) and all the translations as provided in the
 * catalogue.csv file. It will collect the information in which file the defaultLanguage occurs.
 *
 * @param tokenOrEmpty  A unique, 6 character language resource token, if available. Set to "" to create a new one.
 * @param foundOn       the parsing date on which the resource was last parsed.
 * @param filePath      the relative path and fileName of the file in which this set was last found.
 * @param translations  all translations available. It will always contain an entry per valid translation, but that
 *                      entry may be empty
 */
class I18nTranslationsSet(
    tokenOrEmpty: String, var foundOn: LocalDateTime, var filePath: String,
    val translations: MutableMap<I18nLanguage, String>
) {

    /**
     * The set of languages supported
     */
    enum class I18nLanguage {
        ANY, // use this for Strings which shall not be translated
        EN, // English
        DE, // German
        FR, // French
        IT, // Italian
        NL // Netherlands
    }

    val catalogue = I18nTranslationsCatalogue.singleton()
    val referenceText = if ((translations[I18nLanguage.ANY] ?: "").isNotEmpty()) translations[I18nLanguage.ANY]
        else translations[catalogue.defaultLanguage()]
    val shortText: String = generateShortText(referenceText)
    val resourceReference = if (tokenOrEmpty.isEmpty())
            I18nTranslationsCatalogue.generateNewToken(catalogue.catalogueI18nSets.keys) + "|" + shortText
        else
            "$tokenOrEmpty|$shortText"
    val token = resourceReference.substring(0, 6)

    /**
     * Append this translation set to the csv-catalogue output including the new line character at the end. This
     * will also do csv-encoding
     *
     * @param catalogueCsv the csv output
     */
    fun appendToCatalogueCsv(catalogueCsv: StringBuilder) {
        catalogueCsv
            .append(token).append(";")
            .append(foundOn.format(dtFormatter)).append(";")
            .append(filePath)
        for (language in I18nLanguage.entries) {
            catalogueCsv.append(";").append(
                I18nUtilities.encodeCsvEntry(translations[language] ?: "")
                    .replace("\t", "  ")
            )
        }
        catalogueCsv.append("\n")
    }

    companion object {

        private val dtFormatter : DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        /**
         * Create a translation set from a single catalogue record.
         *
         * @param catalogueRecord the record to use
         * @return the translation set or null on all errors.
         */
        fun fromCatalogueRecord(catalogueRecord: MutableMap<String, String>
        ): I18nTranslationsSet? {
            if (catalogueRecord.isEmpty()) return null
            // get the entries by csv-decoding first
            val token6 = catalogueRecord["token"] ?: return null
            val foundOn = try {
                LocalDateTime.from(dtFormatter.parse(catalogueRecord["foundOn"] ?: ""))
            } catch (_: Exception) {
                LocalDateTime.from(dtFormatter.parse("1970-01-01 00:00:00"))
            }
            val filePath: String = catalogueRecord["filePath"] ?: ""
            val translations: MutableMap<I18nLanguage, String> = mutableMapOf()
            for (language in I18nLanguage.entries)
                translations[language] = catalogueRecord[language.toString()] ?: ""
            return I18nTranslationsSet(token6, foundOn, filePath,
                translations)
        }

        /**
         * Generate a short text of up to 24 characters of the original text, using only characters of ASCII-code points
         * 32..126 (space ... ~)
         *
         * @return the token generated
         */
        private fun generateShortText(text: String?): String {
            if (text == null) return ""
            val buffer = StringBuilder()
            var i = 0
            while ((i < text.length) && (i < 24)) {
                // replace all quotes.
                if ((text[i] == '"') || (text[i] == '\'') || (text[i] == '`')) buffer.append('°')
                else if (text[i] == '\\') buffer.append('^')
                else if ((text[i].code >= 32) && (text[i].code <= 126)) buffer.append(text[i])
                if ((i == 23) && (i < text.length - 1)) buffer.append("...")
                i++
            }
            return buffer.toString()
        }


    }
}