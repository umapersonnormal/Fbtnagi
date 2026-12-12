package com.camfbt.app.osc

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Erro ao ler um pacote OSC mal formado. */
class OscFormatException(message: String) : Exception(message)

/**
 * Uma mensagem OSC 1.0: endereço + argumentos.
 *
 * Tipos suportados: Float ('f'), Int ('i') e String ('s').
 * Formato no fio (especificação OSC 1.0):
 * - endereço em texto, terminado com byte 0 e completado com zeros até múltiplo de 4;
 * - "type tag" (ex.: ",fff"), com o mesmo preenchimento;
 * - argumentos em big-endian (4 bytes cada número).
 */
data class OscMessage(val address: String, val args: List<Any>) {

    init {
        require(address.startsWith("/")) { "Endereço OSC precisa começar com '/': $address" }
        args.forEach {
            require(it is Float || it is Int || it is String) {
                "Tipo de argumento não suportado: ${it::class.java.simpleName}"
            }
        }
    }

    /** Texto de tipos, ex.: ",fff" para três floats. */
    val typeTags: String
        get() = buildString {
            append(',')
            args.forEach {
                append(
                    when (it) {
                        is Float -> 'f'
                        is Int -> 'i'
                        else -> 's'
                    }
                )
            }
        }

    /** Converte a mensagem nos bytes que vão dentro do pacote UDP. */
    fun encode(): ByteArray {
        val out = ByteArrayOutputStream(64)
        writePaddedString(out, address)
        writePaddedString(out, typeTags)
        val num = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
        for (arg in args) {
            when (arg) {
                is Float -> {
                    num.clear(); num.putFloat(arg); out.write(num.array(), 0, 4)
                }
                is Int -> {
                    num.clear(); num.putInt(arg); out.write(num.array(), 0, 4)
                }
                is String -> writePaddedString(out, arg)
            }
        }
        return out.toByteArray()
    }

    /** Valores em texto curto, para mostrar na tela (ex.: "0.100, 1.000, -0.250"). */
    fun argsToDisplay(): String = args.joinToString(", ") {
        when (it) {
            is Float -> String.format(java.util.Locale.US, "%.3f", it)
            else -> it.toString()
        }
    }

    companion object {
        /** Atalho para as mensagens do VRChat: 3 floats (X, Y, Z). */
        fun vector3(address: String, x: Float, y: Float, z: Float): OscMessage =
            OscMessage(address, listOf(x, y, z))

        /**
         * Lê bytes recebidos e devolve a mensagem.
         * @throws OscFormatException se o pacote não for OSC válido (ou for um bundle).
         */
        fun decode(data: ByteArray, length: Int = data.size): OscMessage {
            if (length <= 0 || length > data.size) throw OscFormatException("Tamanho inválido: $length")
            if (length % 4 != 0) throw OscFormatException("Tamanho não é múltiplo de 4: $length")
            val reader = Reader(data, length)
            val address = reader.readString()
            if (address == "#bundle") throw OscFormatException("Bundles OSC não são suportados")
            if (!address.startsWith("/")) throw OscFormatException("Endereço não começa com '/': $address")
            val tags = reader.readString()
            if (!tags.startsWith(",")) throw OscFormatException("Type tag não começa com ',': $tags")
            val args = ArrayList<Any>(tags.length - 1)
            for (tag in tags.substring(1)) {
                args += when (tag) {
                    'f' -> reader.readFloat()
                    'i' -> reader.readInt()
                    's' -> reader.readString()
                    else -> throw OscFormatException("Tipo '$tag' não suportado")
                }
            }
            if (reader.pos != length) throw OscFormatException("Sobraram ${length - reader.pos} bytes no pacote")
            return OscMessage(address, args)
        }

        /** Escreve texto + byte 0 + zeros até completar múltiplo de 4. */
        private fun writePaddedString(out: ByteArrayOutputStream, s: String) {
            val bytes = s.toByteArray(Charsets.UTF_8)
            out.write(bytes)
            val padding = 4 - (bytes.size % 4) // sempre de 1 a 4 zeros
            repeat(padding) { out.write(0) }
        }
    }

    /** Leitor sequencial de um pacote OSC. */
    private class Reader(private val data: ByteArray, private val length: Int) {
        var pos = 0
            private set

        fun readString(): String {
            val start = pos
            var end = start
            while (end < length && data[end] != 0.toByte()) end++
            if (end >= length) throw OscFormatException("Texto sem terminador na posição $start")
            val text = String(data, start, end - start, Charsets.UTF_8)
            val next = start + ((end - start) / 4 + 1) * 4
            if (next > length) throw OscFormatException("Preenchimento do texto incompleto na posição $start")
            pos = next
            return text
        }

        fun readFloat(): Float = java.lang.Float.intBitsToFloat(readInt())

        fun readInt(): Int {
            if (pos + 4 > length) throw OscFormatException("Número cortado na posição $pos")
            val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.BIG_ENDIAN).int
            pos += 4
            return v
        }
    }
}
