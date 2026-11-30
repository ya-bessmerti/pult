package app.pult.remote.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import app.pult.remote.protocol.IrStyle
import app.pult.remote.protocol.HyundaiKey
import app.pult.remote.protocol.RemoteKey
import app.pult.remote.protocol.SamsungIr
import kotlin.math.abs

class IrTransmitter(context: Context) {
    private val manager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    val available: Boolean
        get() = manager?.hasIrEmitter() == true

    fun send(key: RemoteKey, style: IrStyle) {
        val ir = manager ?: return
        if (!ir.hasIrEmitter()) return
        val frames = if (key == RemoteKey.POWER) 2 else 1
        val pattern = SamsungIr.pattern(key.ir, style, frames)
        ir.transmit(carrier(ir), pattern)
    }

    fun sendHyundai(key: HyundaiKey) {
        val ir = manager ?: return
        if (!ir.hasIrEmitter()) return
        val frames = if (key == HyundaiKey.POWER) 2 else 1
        ir.transmit(carrier(ir), SamsungIr.pattern(key.ir, IrStyle.NEC, frames))
    }

    fun sendNec(code: Long) {
        val ir = manager ?: return
        if (!ir.hasIrEmitter()) return
        ir.transmit(carrier(ir), SamsungIr.pattern(code, IrStyle.NEC, frames = 2))
    }

    private fun carrier(ir: ConsumerIrManager): Int {
        val ranges = ir.carrierFrequencies ?: return SamsungIr.FREQUENCY
        if (ranges.any { SamsungIr.FREQUENCY in it.minFrequency..it.maxFrequency }) {
            return SamsungIr.FREQUENCY
        }
        return ranges
            .flatMap { listOf(it.minFrequency, it.maxFrequency) }
            .minByOrNull { abs(it - SamsungIr.FREQUENCY) }
            ?: SamsungIr.FREQUENCY
    }
}
