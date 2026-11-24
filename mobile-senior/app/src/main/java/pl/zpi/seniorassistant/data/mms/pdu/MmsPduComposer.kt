package pl.zpi.seniorassistant.data.mms.pdu

object MmsPduComposer {

    fun sendReq(recipient: String, transactionId: String, parts: List<MmsPart>): ByteArray {
        val smil = parts.firstOrNull { it.contentType == ContentTypes.SMIL && it.contentId != null }
        val writer = WspWriter()
            .octet(MmsHeaders.MESSAGE_TYPE).octet(MmsHeaders.TYPE_SEND_REQ)
            .octet(MmsHeaders.TRANSACTION_ID).textString(transactionId)
            .octet(MmsHeaders.MMS_VERSION).shortInteger(MmsHeaders.VERSION_1_2)
            .octet(MmsHeaders.FROM).withLength { octet(MmsHeaders.INSERT_ADDRESS) }
            .octet(MmsHeaders.TO).textString(MmsAddress.encode(recipient))
            .octet(MmsHeaders.MESSAGE_CLASS).octet(MmsHeaders.CLASS_PERSONAL)
            .octet(MmsHeaders.PRIORITY).octet(MmsHeaders.PRIORITY_NORMAL)
            .octet(MmsHeaders.DELIVERY_REPORT).octet(MmsHeaders.VALUE_NO)
            .octet(MmsHeaders.READ_REPORT).octet(MmsHeaders.VALUE_NO)
            .octet(MmsHeaders.CONTENT_TYPE)

        if (smil != null) {
            writer.withLength {
                writeMediaType(this, ContentTypes.MULTIPART_RELATED)
                octet(MmsHeaders.PARAM_START).textString(smil.contentId!!)
                octet(MmsHeaders.PARAM_TYPE).textString(ContentTypes.SMIL)
            }
        } else {
            writeMediaType(writer, ContentTypes.MULTIPART_MIXED)
        }

        writer.uintvar(parts.size.toLong())
        parts.forEach { writePart(writer, it) }
        return writer.toByteArray()
    }

    fun notifyRespInd(transactionId: String): ByteArray = WspWriter()
        .octet(MmsHeaders.MESSAGE_TYPE).octet(MmsHeaders.TYPE_NOTIFYRESP_IND)
        .octet(MmsHeaders.TRANSACTION_ID).textString(transactionId)
        .octet(MmsHeaders.MMS_VERSION).shortInteger(MmsHeaders.VERSION_1_2)
        .octet(MmsHeaders.STATUS).octet(MmsHeaders.STATUS_RETRIEVED)
        .octet(MmsHeaders.REPORT_ALLOWED).octet(MmsHeaders.VALUE_NO)
        .toByteArray()

    private fun writePart(writer: WspWriter, part: MmsPart) {
        val headers = WspWriter().apply {
            withLength {
                writeMediaType(this, part.contentType)
                part.charset?.let { octet(MmsHeaders.PARAM_CHARSET).shortInteger(it) }
                part.name?.let { octet(MmsHeaders.PARAM_NAME).textString(it) }
            }
            part.contentLocation?.let { octet(MmsHeaders.PART_CONTENT_LOCATION).textString(it) }
            part.contentId?.let { octet(MmsHeaders.PART_CONTENT_ID).quotedString(it) }
        }.toByteArray()

        writer.uintvar(headers.size.toLong())
        writer.uintvar(part.data.size.toLong())
        writer.bytes(headers)
        writer.bytes(part.data)
    }

    private fun writeMediaType(writer: WspWriter, type: String) {
        val code = ContentTypes.codeOf(type)
        if (code != null) writer.shortInteger(code) else writer.textString(type)
    }
}
