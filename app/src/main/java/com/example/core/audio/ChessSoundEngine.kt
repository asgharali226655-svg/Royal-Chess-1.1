package com.example.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.example.core.chess.engine.ChessMove
import com.example.core.chess.engine.GameStatus
import com.example.core.chess.model.PieceColor
import java.util.EnumMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ChessSoundEffect {
    MOVE,
    CAPTURE,
    CHECK,
    CASTLE_OR_PROMOTION,
    GAME_VICTORY,
    GAME_DEFEAT,
    GAME_DRAW
}

/**
 * Programmatic, low-latency chess sound synthesizer backed by Android [AudioTrack] PCM buffers.
 * Requires zero external .mp3 or .wav assets and runs entirely off the UI thread.
 */
object ChessSoundEngine {

    private const val TAG = "RoyalChessAudio"
    private const val SAMPLE_RATE = 44_100

    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "royal-chess-audio").apply { isDaemon = true }
    }

    private val bufferCache: MutableMap<ChessSoundEffect, ShortArray> = EnumMap(ChessSoundEffect::class.java)

    /**
     * Selects and plays the most appropriate tactile chess sound for a completed move transition.
     */
    fun playForMoveTransition(
        move: ChessMove,
        resultingStatus: GameStatus,
        playerSide: PieceColor?,
        soundEnabled: Boolean
    ) {
        if (!soundEnabled) return

        val effect = when {
            resultingStatus.isGameOver -> {
                when {
                    resultingStatus.isDraw -> ChessSoundEffect.GAME_DRAW
                    playerSide == null -> ChessSoundEffect.GAME_VICTORY
                    resultingStatus.winner == playerSide -> ChessSoundEffect.GAME_VICTORY
                    else -> ChessSoundEffect.GAME_DEFEAT
                }
            }
            resultingStatus == GameStatus.CHECK -> ChessSoundEffect.CHECK
            move.isCastlingKingSide || move.isCastlingQueenSide || move.promotion != null -> {
                ChessSoundEffect.CASTLE_OR_PROMOTION
            }
            move.capturedPiece != null || move.isEnPassant -> ChessSoundEffect.CAPTURE
            else -> ChessSoundEffect.MOVE
        }
        play(effect, soundEnabled = true)
    }

    fun playGameOver(isVictory: Boolean, isDraw: Boolean, soundEnabled: Boolean) {
        if (!soundEnabled) return
        val effect = when {
            isDraw -> ChessSoundEffect.GAME_DRAW
            isVictory -> ChessSoundEffect.GAME_VICTORY
            else -> ChessSoundEffect.GAME_DEFEAT
        }
        play(effect, soundEnabled = true)
    }

    fun play(effect: ChessSoundEffect, soundEnabled: Boolean) {
        if (!soundEnabled) return
        audioExecutor.execute {
            try {
                val samples = getOrSynthesize(effect)
                playPcmSamples(samples)
            } catch (t: Throwable) {
                Log.w(TAG, "Audio playback skipped (${effect.name}): ${t.message}")
            }
        }
    }

    private fun getOrSynthesize(effect: ChessSoundEffect): ShortArray {
        synchronized(bufferCache) {
            bufferCache[effect]?.let { return it }
            val generated = when (effect) {
                ChessSoundEffect.MOVE -> synthesizeWoodenMove()
                ChessSoundEffect.CAPTURE -> synthesizeCaptureImpact()
                ChessSoundEffect.CHECK -> synthesizeCheckChime()
                ChessSoundEffect.CASTLE_OR_PROMOTION -> synthesizeAscendingChime()
                ChessSoundEffect.GAME_VICTORY -> synthesizeVictoryFanfare()
                ChessSoundEffect.GAME_DEFEAT -> synthesizeDefeatCadence()
                ChessSoundEffect.GAME_DRAW -> synthesizeDrawCadence()
            }
            bufferCache[effect] = generated
            return generated
        }
    }

    /** Crisp wooden tap / thud (~60 ms). */
    private fun synthesizeWoodenMove(): ShortArray {
        val durationMs = 60
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val rng = Random(42)
        var lpNoise = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val bodyEnv = exp(-t * 58.0)
            val clickEnv = exp(-t * 240.0)
            val freq = 215.0 - 115.0 * (t / 0.06)
            val woodBody = sin(2.0 * PI * freq * t) * bodyEnv * 0.65
            val woodHarmonic = sin(2.0 * PI * (freq * 2.15) * t) * exp(-t * 110.0) * 0.25
            val rawNoise = rng.nextDouble(-1.0, 1.0)
            lpNoise = lpNoise * 0.68 + rawNoise * 0.32
            val transientClick = lpNoise * clickEnv * 0.45

            val sample = (woodBody + woodHarmonic + transientClick).coerceIn(-0.95, 0.95)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Sharper tactile wooden impact for captures (~82 ms). */
    private fun synthesizeCaptureImpact(): ShortArray {
        val durationMs = 82
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val rng = Random(99)
        var prevNoise = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val attackEnv = exp(-t * 42.0)
            val crackEnv = exp(-t * 165.0)
            val primary = sin(2.0 * PI * (310.0 - 140.0 * (t / 0.082)) * t) * attackEnv * 0.62
            val knock = sin(2.0 * PI * 680.0 * t) * exp(-t * 125.0) * 0.34
            val whiteNoise = rng.nextDouble(-1.0, 1.0)
            val crispNoise = (whiteNoise - prevNoise * 0.35) * crackEnv * 0.55
            prevNoise = whiteNoise

            val sample = (primary + knock + crispNoise).coerceIn(-0.98, 0.98)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Alert two-tone metallic bell chime for Check (~180 ms). */
    private fun synthesizeCheckChime(): ShortArray {
        val durationMs = 180
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val split = (SAMPLE_RATE * 0.075).toInt()

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val note1 = if (i < split) {
                val env = exp(-t * 28.0)
                (sin(2.0 * PI * 880.0 * t) * 0.55 + sin(2.0 * PI * 1760.0 * t) * 0.22) * env
            } else {
                0.0
            }
            val note2 = if (i >= split) {
                val t2 = (i - split).toDouble() / SAMPLE_RATE
                val env = exp(-t2 * 22.0)
                (sin(2.0 * PI * 1174.66 * t2) * 0.60 + sin(2.0 * PI * 2349.32 * t2) * 0.20) * env
            } else {
                0.0
            }
            val sample = (note1 + note2).coerceIn(-0.95, 0.95)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Ascending royal chime for Castling & Pawn Promotion (~240 ms). */
    private fun synthesizeAscendingChime(): ShortArray {
        return synthesizeArpeggio(
            frequenciesHz = doubleArrayOf(523.25, 659.25, 783.99, 1046.50),
            stepMs = 52,
            tailMs = 95,
            decayRate = 18.0
        )
    }

    /** Triumphant ascending fanfare for Victory (~430 ms). */
    private fun synthesizeVictoryFanfare(): ShortArray {
        return synthesizeArpeggio(
            frequenciesHz = doubleArrayOf(523.25, 659.25, 783.99, 1046.50),
            stepMs = 75,
            tailMs = 205,
            decayRate = 9.5
        )
    }

    /** Gentle descending cadence for Defeat (~380 ms). */
    private fun synthesizeDefeatCadence(): ShortArray {
        return synthesizeArpeggio(
            frequenciesHz = doubleArrayOf(392.00, 349.23, 293.66, 261.63),
            stepMs = 75,
            tailMs = 155,
            decayRate = 11.0
        )
    }

    /** Balanced neutral two-note cadence for Draws (~260 ms). */
    private fun synthesizeDrawCadence(): ShortArray {
        return synthesizeArpeggio(
            frequenciesHz = doubleArrayOf(587.33, 523.25),
            stepMs = 95,
            tailMs = 165,
            decayRate = 12.0
        )
    }

    private fun synthesizeArpeggio(
        frequenciesHz: DoubleArray,
        stepMs: Int,
        tailMs: Int,
        decayRate: Double
    ): ShortArray {
        val totalMs = stepMs * (frequenciesHz.size - 1) + tailMs
        val count = (SAMPLE_RATE * totalMs) / 1000
        val out = ShortArray(count)

        for (i in 0 until count) {
            val timeSec = i.toDouble() / SAMPLE_RATE
            var mix = 0.0
            for (n in frequenciesHz.indices) {
                val noteStartSec = (n * stepMs) / 1000.0
                if (timeSec >= noteStartSec) {
                    val localT = timeSec - noteStartSec
                    val attack = (localT / 0.008).coerceAtMost(1.0)
                    val env = attack * exp(-localT * decayRate)
                    val f = frequenciesHz[n]
                    mix += (sin(2.0 * PI * f * localT) * 0.45 +
                        sin(2.0 * PI * (f * 2.0) * localT) * 0.14) * env
                }
            }
            val sample = mix.coerceIn(-0.92, 0.92)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun playPcmSamples(samples: ShortArray) {
        val bufferBytes = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = ((samples.size * 1000L) / SAMPLE_RATE) + 35L
            Thread.sleep(durationMs)
        } finally {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
    }
}
