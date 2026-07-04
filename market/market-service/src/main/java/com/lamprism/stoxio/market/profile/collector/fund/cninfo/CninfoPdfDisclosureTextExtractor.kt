package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.springframework.stereotype.Service

/**
 * Extracts text from CNINFO PDF disclosure files.
 *
 * @author RollW
 */
@Service
class CninfoPdfDisclosureTextExtractor : CninfoDisclosureTextExtractor {
    override fun extract(bytes: ByteArray): String? {
        if (bytes.isEmpty()) {
            return null
        }
        return runCatching {
            Loader.loadPDF(bytes).use { document ->
                val text = PDFTextStripper().getText(document).trim()
                if (text.isEmpty()) {
                    null
                } else {
                    text
                }
            }
        }.getOrNull()
    }
}
