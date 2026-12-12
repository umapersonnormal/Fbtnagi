package com.camfbt.app.diagnostics

/** Estatística de um endereço OSC: total recebido e frequência atual. */
data class AddressStats(val address: String, val total: Long, val hz: Double)

/**
 * Mede a frequência (Hz = pacotes por segundo) de cada endereço,
 * olhando só a janela de tempo recente ([windowNanos], padrão 2 s).
 * Se os pacotes param de chegar, a frequência cai para 0.
 * Seguro para usar de várias threads.
 */
class PacketRateMeter(private val windowNanos: Long = 2_000_000_000L) {

    private val times = HashMap<String, ArrayDeque<Long>>()
    private val totals = HashMap<String, Long>()

    /** Registra a chegada de um pacote em [address] no instante [nowNanos]. */
    @Synchronized
    fun record(address: String, nowNanos: Long) {
        times.getOrPut(address) { ArrayDeque() }.addLast(nowNanos)
        totals[address] = (totals[address] ?: 0L) + 1
        prune(address, nowNanos)
    }

    /** Frequência atual de [address], em Hz. */
    @Synchronized
    fun rateHz(address: String, nowNanos: Long): Double {
        prune(address, nowNanos)
        val q = times[address] ?: return 0.0
        if (q.size < 2) return 0.0
        val span = q.last() - q.first()
        if (span <= 0) return 0.0
        return (q.size - 1) * 1_000_000_000.0 / span
    }

    /** Fotografia de todos os endereços, em ordem alfabética. */
    @Synchronized
    fun snapshot(nowNanos: Long): List<AddressStats> =
        totals.keys.sorted().map { AddressStats(it, totals[it] ?: 0L, rateHz(it, nowNanos)) }

    @Synchronized
    fun clear() {
        times.clear()
        totals.clear()
    }

    private fun prune(address: String, nowNanos: Long) {
        val q = times[address] ?: return
        while (q.isNotEmpty() && nowNanos - q.first() > windowNanos) q.removeFirst()
    }
}
