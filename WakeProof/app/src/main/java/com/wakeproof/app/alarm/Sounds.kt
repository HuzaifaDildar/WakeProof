package com.wakeproof.app.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.wakeproof.app.data.Defaults
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

data class SoundOption(val title: String, val uri: String)

object Sounds {
    fun options(ctx: Context): List<SoundOption> {
        val list = mutableListOf(SoundOption("WakeProof Beep (built-in)", Defaults.BUILTIN_BEEP))
        try {
            val rm = RingtoneManager(ctx).apply { setType(RingtoneManager.TYPE_ALARM) }
            rm.cursor.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    list += SoundOption(title, rm.getRingtoneUri(c.position).toString())
                }
            }
        } catch (_: Exception) { /* storage not readable: built-in beep remains available */ }
        return list
    }

    fun titleOf(ctx: Context, uri: String): String =
        options(ctx).firstOrNull { it.uri == uri }?.title ?: "Custom sound"

    val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Returns a prepared, looping player using the ALARM stream. Falls back to the built-in beep. */
    fun createPlayer(ctx: Context, uri: String, loop: Boolean = true): MediaPlayer {
        fun make(src: String): MediaPlayer {
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(alarmAttrs)
                if (src == Defaults.BUILTIN_BEEP) mp.setDataSource(beepFile(ctx).absolutePath)
                else mp.setDataSource(ctx, Uri.parse(src))
                mp.isLooping = loop
                mp.prepare()
                return mp
            } catch (e: Exception) {
                mp.release(); throw e
            }
        }
        return try { make(uri) } catch (_: Exception) { make(Defaults.BUILTIN_BEEP) }
    }

    /** Generates (once) a small WAV: three 880 Hz beeps then a pause. Works fully offline. */
    fun beepFile(ctx: Context): File {
        val f = File(ctx.cacheDir, "wakeproof_beep_v1.wav")
        if (f.exists() && f.length() > 44) return f
        val rate = 22050
        val pattern = listOf(0.22 to true, 0.12 to false, 0.22 to true, 0.12 to false, 0.22 to true, 0.70 to false)
        val total = pattern.sumOf { (it.first * rate).toInt() }
        val buf = ByteBuffer.allocate(44 + total * 2).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()).putInt(36 + total * 2).put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray()).putInt(total * 2)
        for ((dur, on) in pattern) {
            val n = (dur * rate).toInt()
            for (i in 0 until n) {
                val env = minOf(1.0, minOf(i, n - i) / (rate * 0.01))
                val v = if (on) sin(2 * PI * 880.0 * i / rate) * 0.8 * env else 0.0
                buf.putShort((v * Short.MAX_VALUE).toInt().toShort())
            }
        }
        f.writeBytes(buf.array())
        return f
    }
}
