package app.pult.remote.protocol

/**
 * Android TV Remote protocol v2 messages.
 * Pairing is the Polo outer message. Commands are RemoteMessage.
 */
object AtvMessages {
    private const val STATUS_OK = 200L
    private const val HEXADECIMAL = 3L
    private const val ROLE_INPUT = 1L
    private const val SHORT_PRESS = 3L

    /** Ping, key injection and power. */
    private const val WANTED = 1 or 2 or 32

    /** Legacy clients send this feature word. Used only when the TV offers no key bit. */
    private const val LEGACY = 622

    fun featuresToRequest(offered: Int): Int {
        val use = offered and WANTED
        return if (offered == 0 || use and 2 == 0) LEGACY else use
    }

    fun pairingRequest(clientName: String): ByteArray {
        val request = Proto.fieldString(1, "atvremote") + Proto.fieldString(2, clientName)
        return outer(Proto.fieldBytes(10, request))
    }

    fun options(): ByteArray {
        val encoding = Proto.fieldVarint(1, HEXADECIMAL) + Proto.fieldVarint(2, 6)
        val body = Proto.fieldBytes(1, encoding) + Proto.fieldVarint(3, ROLE_INPUT)
        return outer(Proto.fieldBytes(20, body))
    }

    fun configuration(): ByteArray {
        val encoding = Proto.fieldVarint(1, HEXADECIMAL) + Proto.fieldVarint(2, 6)
        val body = Proto.fieldBytes(1, encoding) + Proto.fieldVarint(2, ROLE_INPUT)
        return outer(Proto.fieldBytes(30, body))
    }

    fun secret(digest: ByteArray): ByteArray =
        outer(Proto.fieldBytes(40, Proto.fieldBytes(1, digest)))

    fun configure(features: Int): ByteArray {
        val info = Proto.fieldString(1, "Pult") +
            Proto.fieldString(2, "Pult") +
            Proto.fieldVarint(3, 1) +
            Proto.fieldString(4, "14") +
            Proto.fieldString(5, "app.pult.remote") +
            Proto.fieldString(6, "1.0")
        val body = Proto.fieldVarint(1, features.toLong()) + Proto.fieldBytes(2, info)
        return Proto.fieldBytes(1, body)
    }

    fun setActive(active: Int): ByteArray =
        Proto.fieldBytes(2, Proto.fieldVarint(1, active.toLong()))

    fun ping(first: Int, second: Int?): ByteArray {
        var body = Proto.fieldVarint(1, first.toLong())
        if (second != null) body += Proto.fieldVarint(2, second.toLong())
        return Proto.fieldBytes(9, body)
    }

    fun key(code: Int): ByteArray {
        val body = Proto.fieldVarint(1, code.toLong()) + Proto.fieldVarint(2, SHORT_PRESS)
        return Proto.fieldBytes(10, body)
    }

    private fun outer(payload: ByteArray): ByteArray =
        Proto.fieldVarint(1, 2) + Proto.fieldVarint(2, STATUS_OK) + payload
}
