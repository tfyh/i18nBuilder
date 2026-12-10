package org.tfyh.i18nBuilder

import java.io.File
import java.util.Locale
import kotlin.String

/**
 * The parent for the code and configuration parser, handling the file access.
 */
class I18nParser(val i18nBuilder: I18nBuilder) {

    val parsedTokens: MutableList<String> = mutableListOf()
    val codeParser: ParserIF = I18nCodeParser(i18nBuilder, parsedTokens)
    val configParser: ParserIF = I18nConfigParser(i18nBuilder, parsedTokens)

    /**
     * A welcome message to display at the console and to put in front of the log.
     * @param suffix the suffix of the files to parse. Used to identify the parser: if the suffix is empty, the
     * configuration parser will be used
     * @param replace set true to replace the detected incomplete or missing language strings or resource references.
     */
    fun logWelcomeMessage(suffix: String, replace: Boolean) {
        val typeString = if (suffix.isEmpty()) "configuration" else "$suffix-code"
        i18nBuilder.log("")
        i18nBuilder.log("Parser started for $typeString files.")
        i18nBuilder.log("-----------------------------------------")
        if (replace) i18nBuilder.log("The $typeString will be updated.")
        else i18nBuilder.log("Only the catalogue and the language resource files will be updated.")
    }

    /**
     * Scan the directory and parse all files for internationalisation Strings. Drilldown the entire Branch. Parsed
     * i18n texts will be recorded, updated, and merged into the catalogue.
     * @param directory name of the directory to scan.
     * @param exclude a list of subdirectory names which shall be excluded from parsing
     * @param suffix the suffix of the files to parse. Used to identify the parser: if the suffix is empty, the
     * configuration parser will be used
     * @param replace set true to replace the detected incomplete or missing language strings or resource references.
     */
    fun parseBranch(directory: String, exclude: List<String>, suffix: String, replace: Boolean) {
        i18nBuilder.log("scanning directory '$directory'.")
        val files = File(directory).list()
        if (files != null)
            for (filename in files) {
                val filePath = directory + File.separator + filename
                val currentFile = File(filePath)
                if (currentFile.isDirectory && !filename.startsWith(".") && (exclude.indexOf(filename) == -1))
                // drill down for directories
                    parseBranch(filePath, listOf(), suffix, replace)
                else if (! filename.startsWith(".") && (suffix.isEmpty() ||
                    filename.lowercase(Locale.getDefault()).endsWith(".$suffix"))) {
                    // parse for files with appropriate suffix (code) or no suffix (configuration)
                    i18nBuilder.log(" > parsing file '$filename'.")
                    val file = File(filePath)
                    val fileContents: String = file.readText(Charsets.UTF_8)
                    if (fileContents.isEmpty())
                        i18nBuilder.log("   > $filePath: File empty, not found or access denied.")
                    else {
                        val selectedParser = if (suffix.isEmpty()) configParser else codeParser
                        val newContents = selectedParser.parseContents(fileContents, filePath)
                        if ((newContents != null) && replace) {
                            i18nBuilder.replaceContents(filePath, newContents)
                            i18nBuilder.log("   > updated.")
                            val removed = I18nTranslationsCatalogue.singleton().
                                            removeObsoleteTokens(filePath, selectedParser.tokensInBlock)
                            if (removed.isNotEmpty())
                                i18nBuilder.log("   > removed the following obsolete tokens $removed from the catalogue")
                        } else {
                            if (replace)
                                i18nBuilder.log("   > up to date.")
                            else
                                i18nBuilder.log("   > replacing deactivated: not up to date, but not saved.")
                        }
                    }
                }
            }
    }
}