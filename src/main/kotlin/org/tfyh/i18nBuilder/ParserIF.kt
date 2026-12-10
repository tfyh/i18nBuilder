package org.tfyh.i18nBuilder

interface ParserIF {
    /**
     * the tokens passed by when parsing a contents block.
     */
    val tokensInBlock: MutableList<String>
    /**
     * Parse a file and replace i18n resources where applicable. Clear the tokensInBlock var and collect all tokens
     * found while parsing the fileContents
     * @param content the contents to parse
     * @param filePath the String which shall be logged as source file path, usually the full file path from which
     * the content was taken
     * @return the changed content or null in case of no changes
     */
    fun parseContents(content: String, filePath: String): String?
}