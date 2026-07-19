package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.market.instrument.recall.InstrumentRecallSourceException
import com.lamprism.stoxio.network.health.SourceFailureKind
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses EastMoney fund ranking responses, including its JavaScript object wrapper.
 *
 * @author RollW
 */
class EastMoneyFundRankParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(body: String, exchangeTraded: Boolean): List<EastMoneyFundRankRow> {
        val payload = extractPayload(body)
            ?: throw invalidResponse("EastMoney fund ranking response has no object payload.")
        val root = readRoot(payload)
        val errorCode = root.path(ERROR_CODE_FIELD).asInt(SUCCESS_ERROR_CODE)
        if (errorCode == ACCESS_DENIED_ERROR_CODE) {
            throw InstrumentRecallSourceException(
                failureKind = SourceFailureKind.ACCESS_DENIED,
                message = "EastMoney fund ranking access was denied.",
            )
        }
        if (root.has(ERROR_CODE_FIELD) && errorCode != SUCCESS_ERROR_CODE) {
            throw invalidResponse("EastMoney fund ranking returned error code $errorCode.")
        }
        val rows = root.path(DATA_FIELD)
        if (!rows.isArray) {
            throw invalidResponse("EastMoney fund ranking response has no data rows.")
        }
        return rows.mapNotNull { node ->
            val fields = node.asString("").split(',')
            if (fields.size < MINIMUM_FIELD_COUNT) {
                return@mapNotNull null
            }
            val code = fields[0].trim()
            val name = fields[1].trim()
            if (code.isEmpty() || name.isEmpty()) {
                return@mapNotNull null
            }
            val category = if (exchangeTraded && fields.size > EXCHANGE_FUND_TYPE_INDEX) {
                fields[EXCHANGE_FUND_TYPE_INDEX].trim().ifEmpty { null }
            } else {
                null
            }
            EastMoneyFundRankRow(code, name, category)
        }
    }

    private fun readRoot(payload: String): JsonNode {
        val strict = runCatching { objectMapper.readTree(payload) }
        strict.getOrNull()?.let { root -> return root }

        val normalized = quoteUnquotedFieldNames(payload)
        if (normalized == payload) {
            throw parserError(strict.exceptionOrNull())
        }
        return runCatching { objectMapper.readTree(normalized) }
            .getOrElse { cause -> throw parserError(cause) }
    }

    private fun extractPayload(body: String): String? {
        val objectStart = body.indexOf('{')
        val objectEnd = body.lastIndexOf('}')
        if (objectStart < 0 || objectEnd <= objectStart) {
            return null
        }
        return body.substring(objectStart, objectEnd + 1)
    }

    private fun quoteUnquotedFieldNames(value: String): String {
        val result = StringBuilder(value.length + FIELD_NAME_BUFFER_SIZE)
        var inString = false
        var escaped = false
        var index = 0
        while (index < value.length) {
            val character = value[index]
            if (inString) {
                result.append(character)
                if (escaped) {
                    escaped = false
                } else if (character == '\\') {
                    escaped = true
                } else if (character == '"') {
                    inString = false
                }
                index++
                continue
            }
            if (character == '"') {
                inString = true
                result.append(character)
                index++
                continue
            }
            if (!Character.isJavaIdentifierStart(character)) {
                result.append(character)
                index++
                continue
            }
            val tokenStart = index
            index++
            while (index < value.length && Character.isJavaIdentifierPart(value[index])) {
                index++
            }
            var lookahead = index
            while (lookahead < value.length && value[lookahead].isWhitespace()) {
                lookahead++
            }
            if (lookahead < value.length && value[lookahead] == ':') {
                result.append('"')
                result.append(value.substring(tokenStart, index))
                result.append('"')
            } else {
                result.append(value.substring(tokenStart, index))
            }
        }
        return result.toString()
    }

    private fun invalidResponse(message: String): InstrumentRecallSourceException {
        return InstrumentRecallSourceException(SourceFailureKind.INVALID_RESPONSE, message)
    }

    private fun parserError(cause: Throwable?): InstrumentRecallSourceException {
        return InstrumentRecallSourceException(
            failureKind = SourceFailureKind.PARSER_ERROR,
            message = "EastMoney fund ranking response could not be parsed.",
            cause = cause,
        )
    }

    companion object {
        private const val DATA_FIELD = "datas"
        private const val ERROR_CODE_FIELD = "ErrCode"
        private const val SUCCESS_ERROR_CODE = 0
        private const val ACCESS_DENIED_ERROR_CODE = -999
        private const val MINIMUM_FIELD_COUNT = 2
        private const val EXCHANGE_FUND_TYPE_INDEX = 22
        private const val FIELD_NAME_BUFFER_SIZE = 32
    }
}
