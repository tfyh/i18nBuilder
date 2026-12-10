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

class I18nConfigParser(private val i18nBuilder: I18nBuilder,
                       override val tokensInBlock: MutableList<String>
): ParserIF {

    private companion object {
         private val localisedProperties = listOf("item_label", "item_description")
    }

    /**
     * PARSING:
     * Parses the contents of a configuration file, replaces texts which shall be localised and returns the
     * changed file contents or null, if nothing was changed.
     * @param content the csv-contents to parse.
     * @param filePath the file path to be logged in the translations catalogue when merging texts into it.
     * @return the changed content if changes occurred, else null
     */
    override fun parseContents(content: String, filePath: String): String? {
        if (content.isEmpty()) {
            i18nBuilder.log("   > File not found, empty or access denied.")
            return null  // no changes
        }
        tokensInBlock.clear()
        val rows = I18nUtilities.csvToMap(content)
        var fileWasChanged = false
        for (row in rows)
            for (localised in localisedProperties) {
                val resourceReference = row[localised] ?: ""
                if (resourceReference.isNotEmpty()) {
                    val i18nSet = I18nTranslationsCatalogue.singleton().mergeIntoTranslationsCatalogue(
                        resourceReference, filePath, tokensInBlock)
                    if (i18nSet != null) {
                        // update the resource reference
                        row[localised] = i18nSet.resourceReference
                        fileWasChanged = true
                    }
                }
            }
        I18nTranslationsCatalogue.singleton().removeObsoleteTokens(filePath, tokensInBlock)
        return if (fileWasChanged)
            I18nUtilities.mapToCsv(rows)
        else
            null // no changes

    }

}