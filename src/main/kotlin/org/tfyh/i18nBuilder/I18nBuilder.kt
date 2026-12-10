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

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class I18nBuilder {

    companion object {
        const val CATALOGUE_ROOT = "/home/eltern/martin/dev/tfyh/i18n"
    }

    private var replace: Boolean = false
    private val catalogDir: String = "$CATALOGUE_ROOT/"
    private val backupDir: String = "$CATALOGUE_ROOT/backup/"
    private lateinit var catalogue: I18nTranslationsCatalogue

    private val logText = StringBuilder()
    private val dtFormatter : DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    val catalogPath: String = catalogDir + "catalogue.csv"
    val parser: I18nParser = I18nParser(this)

    /**
     * Check whether a file contents contains a backticked form definition which is to be parsed.
     */
    fun isFormDefinitionInStringLiteral(stringLiteral: String): Boolean {
        // if the file contents contains no semicolon or no line break, do not parse.
        if (!stringLiteral.contains(";") || !stringLiteral.contains("\n")) return false
        // if the file contents starts with the form definition table header it is OK.
        if (stringLiteral.startsWith("tags;required;name;value;label;type;class;size;maxlength")) return true
        return false
    }

    /**
     * Add a message to the log and the console
     */
    fun log(logMessage: String) {
        logText.append(logMessage).append("\n")
        println(logMessage)
    }

    /**
     * Change the contents of text file in its entirety, overwriting any existing text. Encodes using UTF-8.
     *
     * @param path         the file path in which the file shall be replaced
     * @param newContents  the new file contents.
     */
    fun replaceContents(path: String, newContents: String) {
        try {
            val f = File(path)
            if (f.exists()) {
                val backupPath = (this.backupDir + f.name + "." + dtFormatter.format(LocalDateTime.now()))
                val backedUp = f.renameTo(File(backupPath))
                if (!backedUp)
                    log("Backup could not be saved before replacement to $backupPath.")
            }
            File(path).writeText(newContents, Charsets.UTF_8)
            log("$path was saved to disc.")
        } catch (e: Exception) {
            log(
                "WARNING\nException " + e.message + " when replacing " + path +
                        ". Please check whether the file was changed.\n"
            )
        }
    }

    /**
     * A welcome message to display at the console and to put in front of the log.
     */
    fun logWelcomeMessage(parsingRoot: String) {
        log("")
        log("I18nBuilder. Starting for '$parsingRoot'")
        log("----------------------------------------------------------------------")
        log("")
    }

    /**
     * The main non-static process.
     */
    fun run(codePath: String, configPath: String, lrfPath: String, replace: Boolean) {
        // initialise late-init var first
        catalogue = I18nTranslationsCatalogue.singleton(this,I18nTranslationsSet.I18nLanguage.EN)

        this.replace = replace
        logWelcomeMessage(catalogPath)
        catalogue.logWelcomeMessage()
        // load the full catalogue
        catalogue.readCatalogue()
        // load the existing language resource files, if the catalogue is not complete.
        catalogue.readLrfFiles(lrfPath)

        // All files need to be parsed to compile the language resources.
        // changes will only be written, if parsing option was set.
        // Start with the code files
        val suffixes: Array<String> = arrayOf("php", "js", "kt")
        for (suffix in suffixes) {
            parser.logWelcomeMessage(suffix, replace)
            parser.parseBranch(codePath, listOf("Config", "resources", "Templates", "Texts", "Tc"), suffix, replace)
        }

        // Continue with the configuration files
        parser.logWelcomeMessage("", replace)
        parser.parseBranch(configPath, listOf(), "", replace)

        log("Parsing completed")
        log("")

        catalogue.saveCatalogue()
        catalogue.saveLrfFiles(lrfPath)
        File(catalogDir + "parser.log").writeText(logText.toString(), Charsets.UTF_8)
    }

}