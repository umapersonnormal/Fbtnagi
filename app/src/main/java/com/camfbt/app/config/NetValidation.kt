package com.camfbt.app.config

/** Dica sobre um IP válido que provavelmente não é o do Quest/PC. */
enum class Ipv4Hint {
    /** IP de rede local comum (192.168.x.x, 10.x.x.x, 172.16-31.x.x). */
    OK,
    /** 127.x.x.x: é o próprio celular. */
    LOOPBACK,
    /** 0.0.0.0: não é um destino. */
    UNSPECIFIED,
    /** 255.255.255.255: endereço de "todos". */
    BROADCAST,
    /** 224.x a 239.x: multicast. */
    MULTICAST,
    /** Parece um IP da internet, não da rede de casa. */
    PUBLIC,
}

/** Validação do IP e da porta digitados pelo usuário. */
object NetValidation {

    /**
     * true se [text] é um IPv4 no formato "a.b.c.d", cada parte de 0 a 255,
     * sem zeros à esquerda (ex.: "192.168.0.15").
     */
    fun isValidIpv4(text: String): Boolean {
        val parts = text.split('.')
        if (parts.size != 4) return false
        return parts.all { p ->
            p.isNotEmpty() && p.length <= 3 && p.all { it in '0'..'9' } &&
                (p == "0" || !p.startsWith("0")) && p.toInt() <= 255
        }
    }

    /** Porta como número de 1 a 65535, ou null se inválida. */
    fun parsePort(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..65535 }

    /** Dica para um IP já validado por [isValidIpv4]. */
    fun hintFor(ip: String): Ipv4Hint {
        val o = ip.split('.').map { it.toInt() }
        return when {
            o[0] == 127 -> Ipv4Hint.LOOPBACK
            o.all { it == 0 } -> Ipv4Hint.UNSPECIFIED
            o.all { it == 255 } -> Ipv4Hint.BROADCAST
            o[0] in 224..239 -> Ipv4Hint.MULTICAST
            o[0] == 10 -> Ipv4Hint.OK
            o[0] == 192 && o[1] == 168 -> Ipv4Hint.OK
            o[0] == 172 && o[1] in 16..31 -> Ipv4Hint.OK
            o[0] == 169 && o[1] == 254 -> Ipv4Hint.OK // rede local sem roteador
            o[0] == 100 && o[1] in 64..127 -> Ipv4Hint.OK // algumas redes de operadora/Tailscale
            else -> Ipv4Hint.PUBLIC
        }
    }
}
