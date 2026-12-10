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

import org.tfyh.i18nBuilder.I18nTranslationsCatalogue.Companion.isToken
import org.tfyh.i18nBuilder.I18nTranslationsSet.I18nLanguage
import java.io.File
import java.time.LocalDateTime
import kotlin.String

class I18nLanguageResource(val lrfPath: String) {

    internal val texts = readResourceFile()

    /**
     * If the text starts with a valid token, true is returned, else false. Note that this case may in very rare cases
     * even occur with a non-token text.
     *
     * @param text the text to check for the token
     * @return true, if a syntactically valid token was found at the start of the text, else false.
     */
    private fun startsWithToken(text: String): Boolean {
        if (text.length < 7) return false
        return isToken(text.substring(0, 6))
    }

    /**
     * INITIALISATION:
     * Read a language resource file into the translations list of this language resource object.
     */
    private fun readResourceFile(): MutableMap<String, String> {
        val texts : MutableMap<String, String> = mutableMapOf()
        val resourceFile = File(lrfPath)
        if (!resourceFile.exists())
            return texts
        val lrfContent = File(lrfPath).readText(Charsets.UTF_8)
        if (lrfContent.isNotEmpty()) {
            val lrfLines = lrfContent.split("\n".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            var resourceText = StringBuilder()
            var token6 = ""
            for (lrfLine in lrfLines) {
                if (startsWithToken(lrfLine)) {
                    if (token6.isNotEmpty())
                        texts[token6] = resourceText.toString()
                    token6 = lrfLine.substring(0, 6)
                    resourceText = StringBuilder(lrfLine.substring(7))
                }
                else if (lrfLine.startsWith("|"))
                    resourceText.append("\n").append(lrfLine.substring(1))
            }
        }
        return texts
    }

    /**
     * Add a translations of this language resource object to the catalogue, if missing. This will either add the new
     * text as new catalogue item if the token does not yet exist or add the translation text if the translation for
     * that catalogue item is null or empty. It will never replace an existing translation in the catalogue.
     */
    fun addMissingTranslationsToCatalogue(catalogue: MutableMap<String, I18nTranslationsSet>,
                              language: I18nLanguage) {
        for (token in texts.keys) {
            val translation = texts[token]
            if (translation != null) {
                val included = catalogue[token]
                if (included == null) {
                    // not in, create a new translations set
                    catalogue[token] = I18nTranslationsSet(token, LocalDateTime.now(), lrfPath,
                    mutableMapOf(language to translation))
                } else {
                    val inCatalogueTranslation = included.translations[language]
                    if (translation.isNotEmpty() && inCatalogueTranslation.isNullOrEmpty())
                        included.translations[language] = translation
                }
            }
        }
    }

}