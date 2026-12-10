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

import org.tfyh.i18nBuilder.I18nTranslationsSet.I18nLanguage
import java.io.BufferedReader
import java.io.File
import java.time.LocalDateTime
import java.util.*

class I18nTranslationsCatalogue {

    // the list of language resources as were read from previous language resource files
    private val appLanguageResources = HashMap<I18nLanguage, I18nLanguageResource>()
    // allSets is a list of all translations sets either from the catalogue or found while parsing
    internal val catalogueI18nSets : MutableMap<String, I18nTranslationsSet> = mutableMapOf()
    // allSets is a list of all translations sets either from the catalogue or found while parsing
    internal val appI18nSets : MutableMap<String, I18nTranslationsSet> = mutableMapOf()
    // parsedSets is a list of those translations sets which were found while parsing, regardless of whether they are new or not
    internal val parsedTokens : MutableList<String> = mutableListOf()
    // newSets is a list of translations sets which were created or replaced while parsing
    internal val newTokens : MutableList<String> = mutableListOf()
    internal val sortedTokenIndex = mutableListOf<String>()
    private var i18nBuilder: I18nBuilder = I18nBuilder()
    private var defaultLanguage: I18nLanguage = I18nLanguage.EN
    fun defaultLanguage() = defaultLanguage

    companion object {

        const val TOKEN_CHARS = "0123456789abcdefghijklmnopqrstuvwyxzABCDEFGHIJKLMNOPQRSTUVWXYZ0"
        const val PREFIX_COLUMNS = "token;foundOn;filePath"

        private val instance = I18nTranslationsCatalogue()

        /**
         * Get the singleton instance. Set i18nBuilder and defaultLanguage at the very first use
         * @param i18nBuilder the builder which uses this catalogue. Set null or omit to keep the previous builder. Do
         * not change it after the first call.
         * @param defaultLanguage the default language. Set null or omit to keep the previous setting. The default's
         * default is English.
         */
        fun singleton(i18nBuilder: I18nBuilder? = null, defaultLanguage: I18nLanguage? = null): I18nTranslationsCatalogue {
            if (i18nBuilder != null) instance.i18nBuilder = i18nBuilder
            if (defaultLanguage != null) instance.defaultLanguage = defaultLanguage
            return instance
        }

        /**
         * If the text starts with a valid token, true is returned, else false. Note that this case may in very rare cases
         * even occur with a non-token text.
         *
         * @param text the text to check for the token
         * @return true, if a syntactically valid token was found at the start of the text, else false.
         */
        fun isToken(text: String): Boolean {
            if (text.length != 6) return false
            for (i in 0..5) if (!TOKEN_CHARS.contains(text[i].toString())) return false
            return true
        }

        /**
         * Generate a random token of 6 characters using only characters of I18nTranslationsCatalogue.tokenChars
         *
         * @return the token generated
         */
        fun generateNewToken(tokenIndex: MutableSet<String>): String {
            var tokenToTest: String = generateRandomToken6()
            while (tokenIndex.contains(tokenToTest))
                tokenToTest = generateRandomToken6()
            return tokenToTest
        }
        /**
         * Generate a random token of 6 characters using only characters of I18nTranslationsCatalogue.tokenChars
         *
         * @return the token generated
         */
        private fun generateRandomToken6(): String {
            val cLen: Int = TOKEN_CHARS.length - 1
            val length = 6
            val buffer = StringBuilder(length)
            val random = Random()
            repeat(length) {
                val randomLimitedInt = (random.nextFloat() * cLen).toInt()
                buffer.append(TOKEN_CHARS[randomLimitedInt])
            }
            return buffer.toString()
        }

    }
    /**
     * INITIALISATION:
     * A welcome message to display at the console and to put in front of the log.
     */
    fun logWelcomeMessage() {
        i18nBuilder.log("")
        i18nBuilder.log("Loading translations catalogue.")
        i18nBuilder.log("-------------------------------")
    }

    /**
     * INITIALISATION:
     * Read the catalogue file into memory.
     */
    fun readCatalogue() {
        catalogueI18nSets.clear()
        parsedTokens.clear()
        newTokens.clear()
        // read file
        val bufferedReader: BufferedReader = File(i18nBuilder.catalogPath).bufferedReader()
        val contents = bufferedReader.use { it.readText() }
        // create new, if not existing
        if (contents.length < PREFIX_COLUMNS.length) {
            i18nBuilder.log("A new catalogue was created at '${i18nBuilder.catalogPath}'.")
            return
        } else {
            // now read the contents
            val i18nMap = I18nUtilities.csvToMap(contents)
            // Read the language definition header.
            for (i18nMapRecord in i18nMap) {
                val i18nSet = I18nTranslationsSet.fromCatalogueRecord(i18nMapRecord)
                if (i18nSet != null)
                    catalogueI18nSets[i18nSet.token] = i18nSet
            }
            i18nBuilder.log("The catalogue was loaded from '${i18nBuilder.catalogPath}'.")
        }
    }

    /**
     * INITIALISATION: Read all language resource files which are already available and add missing translations
     * to the catalogue
     */
    fun readLrfFiles(lrfRoot: String) {
        for (language in I18nLanguage.entries) {
            val lrfPath = lrfRoot + File.separator + language.toString().lowercase() + ".lrf"
            appLanguageResources[language] = I18nLanguageResource(lrfPath)
            appLanguageResources[language]?.addMissingTranslationsToCatalogue(appI18nSets, language)
            i18nBuilder.log("loaded previous app language resource from '$lrfPath'.")
        }
    }

    /**
     * PARSING (code and config):
     * Put a text found into the catalogue. If the text starts with a token this token will be used. If this token is
     * already within the catalogue or else in the previous app language resource file the found entry will be used
     * and null return, if the resource reference text is identical to the one in the catalogue. If either the token
     * points to a text which is different from the catalogue or app or there is no token at all in the text, a
     * translations set will be returned. This is either the one with the matching token, or a new one if the text did
     * not start with a token.
     *
     * @param text           the text to be put. Either a new text or a resource reference staring with a token
     * @param tokensInBlock  Collection of all tokens found while parsing a contents block. The token for the merged
     *                       text will be added.
     * @param filePath       the relative path and fileName of the file currently parsed.
     * @return if the catalogue was changed the catalogue entry which refers to the text after merging, else null
     */
    fun mergeIntoTranslationsCatalogue(text: String, filePath: String, tokensInBlock: MutableList<String>): I18nTranslationsSet? {
        // case 1: token recognised
        if ((text.length > 6) && (text[6] == '|') && isToken(text.substring(0, 6))) {
            val token = text.substring(0, 6)
            // remember activity
            parsedTokens.add(token)
            tokensInBlock.add(token)
            val translation = text.substring(7)
            val currentSet = catalogueI18nSets[token] ?: appI18nSets[token]
            if (currentSet == null) {
                // there is no translations set for this token, neither in the catalogue, nor in the app-set
                val newI18nSet = I18nTranslationsSet(token, LocalDateTime.now(), filePath,
                    mutableMapOf(defaultLanguage to translation))
                // add the translations set to the catalogue
                catalogueI18nSets[token] = newI18nSet
                newTokens.add(token)
                return newI18nSet
            } else {
                val currentMatched = (currentSet.resourceReference == text)
                return if (currentMatched)
                    // token and resource reference are unchanged
                    null
                    // if the text has changed, report the change to trigger an update of the resource reference
                    // in the code or configuration. Catalogues won't change then.
                    else currentSet
            }
        }
        // case 2: no token included
        else {
            val newI18nSet = I18nTranslationsSet("", LocalDateTime.now(), filePath,
                mutableMapOf(defaultLanguage to text))
            val token = newI18nSet.token
            // remember activity
            tokensInBlock.add(token)
            parsedTokens.add(token)
            newTokens.add(token)
            // add the translations set to the catalogue
            catalogueI18nSets[token] = newI18nSet
            // remember activity
            return newI18nSet
        }
    }

    /**
     * After having parsed a specific source tokens which are no longer contained in this source can be
     * removed from the catalogue by calling this function.
     * @param filePath the path of file to which this token is linked
     * @param tokensInBlock the tokens found when parsing the file's content
     * @return the list of tokens of the removed translation sets
     */
    fun removeObsoleteTokens(filePath: String, tokensInBlock: MutableList<String>): String {
        val catalogueKeys = catalogueI18nSets.keys.toList()
        val removed = StringBuilder()
        for (token in catalogueKeys) {
            val i18Set = catalogueI18nSets[token]
            if (i18Set != null) {
                val registeredSource = i18Set.filePath
                // remove the translations set from the catalogue, if it is no more within the parsed source
                if ((registeredSource == filePath) && !tokensInBlock.contains(token)) {
                    catalogueI18nSets.remove(token)
                    removed.append(", ").append(token)
                }
            }
        }
        return if (removed.isEmpty()) "" else removed.toString().substring(2)
    }

    /**
     * For translation sets which have a non-empty any-language-entry the other language translations are removed
     */
    fun removeObsoleteTranslations() {
        val catalogueKeys = catalogueI18nSets.keys.toList()
        for (token in catalogueKeys) {
            val i18Set = catalogueI18nSets[token]
            if (i18Set != null) {
                val anyLanguage = i18Set.translations[I18nLanguage.ANY] ?: ""
                if (anyLanguage.isNotEmpty()) {
                    for (language in I18nLanguage.entries)
                        if (language != I18nLanguage.ANY)
                            i18Set.translations[language] = ""
                }
            }
        }
    }

    fun findExtraAvailableTranslations() {
        // build a text index use the catalogue and the application resource files
        val textIndex: MutableMap<String, MutableMap<String, MutableList<I18nLanguage>>> = mutableMapOf()
        val catalogueAndAppKeys = listOf(catalogueI18nSets.keys.toList(), appI18nSets.keys.toList())
        for (keyList in catalogueAndAppKeys)
            for (token in keyList) {
                val i18Set = catalogueI18nSets[token] ?: appI18nSets[token]
                if (i18Set != null) {
                    val defaultLanguageText = i18Set.translations[defaultLanguage] ?: ""
                    if (defaultLanguageText.isNotEmpty()) {
                        val languagesAvailable: MutableList<I18nLanguage> = mutableListOf()
                        for (language in I18nLanguage.entries)
                            if ((language != I18nLanguage.ANY) && (language != I18nLanguage.EN) &&
                                (i18Set.translations[language] ?: "").isNotEmpty()
                            )
                                languagesAvailable.add(language)
                        if (textIndex[defaultLanguageText] == null)
                            textIndex[defaultLanguageText] = mutableMapOf()
                        textIndex[defaultLanguageText]?.set(token, languagesAvailable)
                    }
                }
            }

        // find extra translations for use in the catalogue
        val catalogueKeys = catalogueI18nSets.keys.toList()
        for (token in catalogueKeys) {
            val i18nSet = catalogueI18nSets[token]
            if ((i18nSet != null) &&  // do not look for translations, if there shall be none
                i18nSet.translations[I18nLanguage.ANY].isNullOrEmpty()) {
                for (language in I18nLanguage.entries)
                    if ((language != I18nLanguage.ANY) && (language != I18nLanguage.EN) &&
                        (i18nSet.translations[language] ?: "null").isEmpty()
                    ) {
                        // the translation for this language is missing
                        val defaultLanguageText = i18nSet.translations[defaultLanguage] ?: ""
                        val availableTranslations = textIndex[defaultLanguageText]
                        if (availableTranslations != null) {
                            // There are translations for this text
                            for (token in availableTranslations.keys)
                                if (token != i18nSet.token) { // exclude the self set for extra translations search
                                    val i18SetOfIndex = catalogueI18nSets[token] ?: appI18nSets[token] ?: continue
                                    if (i18SetOfIndex.translations[language]?.isNotEmpty() ?: false) {
                                        // an extra translation for the same text was found, add it to this translations set
                                        val extraTranslation = i18SetOfIndex.translations[language] ?: ""
                                        i18nSet.translations[language] = extraTranslation
                                        i18nBuilder.log("added extra translation in $language for $defaultLanguageText: $extraTranslation")
                                    }
                                }
                        }
                    }
            }
        }

    }

    /**
     * POSTPROCESSING:
     * Build the sortedTokenIndex to sort translations according to their default language text
     */
    fun buildSortedTokenIndex() {
        sortedTokenIndex.clear()
        val catalogueTextIndex = HashMap<String, String>()
        for (token in catalogueI18nSets.keys) {
            val translationsSet = catalogueI18nSets[token]
            if (translationsSet != null)
            // use the text plus token6 to ensure it is unique.
                catalogueTextIndex[(translationsSet.translations[defaultLanguage]?.lowercase() ?: "") +
                        "|" + translationsSet.token] = translationsSet.token
        }

        // sort the default texts in alphabetical order
        val defaultTexts: Array<String> = catalogueTextIndex.keys.toTypedArray()
        Arrays.sort(defaultTexts)
        // get the corresponding token index
        for (defaultText in defaultTexts)
            sortedTokenIndex.add(catalogueTextIndex[defaultText] ?: "000000")
    }

    /**
     * POSTPROCESSING:
     * save the catalogue after parsing. Translations are sorted using the default language text.
     */
    fun saveCatalogue() {
        findExtraAvailableTranslations()
        removeObsoleteTranslations()
        buildSortedTokenIndex()
        // create the all.csv and language specific output: header
        val catalogueCsv = StringBuilder(PREFIX_COLUMNS)
        for (language in I18nLanguage.entries)
            catalogueCsv.append(";").append(language)
        catalogueCsv.append("\n")
        // always start with the new and replaced sets
        for (token in sortedTokenIndex)
            if (newTokens.contains(token))
                catalogueI18nSets[token]?.appendToCatalogueCsv(catalogueCsv)
        // now add the known ones
        for (token in sortedTokenIndex)
            if (!newTokens.contains(token))
                catalogueI18nSets[token]?.appendToCatalogueCsv(catalogueCsv)
        // replace the catalogue
        i18nBuilder.replaceContents(i18nBuilder.catalogPath, catalogueCsv.toString())

    }

    /**
     * POSTPROCESSING:
     * Get a language resource file as String. Only non-empty texts are added.
     */
    fun getNewLrfContents(language: I18nLanguage): String {
        val lrf = StringBuilder()
        for (token in parsedTokens) {
            val parsedSet = catalogueI18nSets[token]
            if (parsedSet != null) {
                val thisLanguageTranslation = parsedSet.translations[language]
                if (!thisLanguageTranslation.isNullOrEmpty()) {
                    lrf.append(parsedSet.token)
                    for (line in thisLanguageTranslation.split("\n".toRegex()))
                        lrf.append("|").append(line).append("\n")
                }
            }
        }
        return lrf.toString()
    }

    /**
     * POSTPROCESSING:
     * Save all language resource files.
     */
    fun saveLrfFiles(lrfRoot: String) {
        for (language in I18nLanguage.entries) {
            // replace the language resource file
            val lrfString = getNewLrfContents(language)
            val lrfPath = lrfRoot + File.separator + language.toString().lowercase() + ".lrf"
            i18nBuilder.replaceContents(lrfPath, lrfString)
            i18nBuilder.log("language resource file for $language saved")
        }
    }

}