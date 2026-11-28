package app.pult.remote.protocol

import java.util.Base64

object Commands {
    fun click(key: String): String =
        """{"method":"ms.remote.control","params":{"Cmd":"Click","DataOfCmd":"$key","Option":"false","TypeOfRemote":"SendRemoteKey"}}"""

    fun text(value: String): String {
        val encoded = Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
        return """{"method":"ms.remote.control","params":{"Cmd":"$encoded","DataOfCmd":"base64","TypeOfRemote":"SendInputString"}}"""
    }
}

object Ipv4 {
    fun isValid(value: String): Boolean {
        val parts = value.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } && part.toInt() in 0..255
        }
    }
}
