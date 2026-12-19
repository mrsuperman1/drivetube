package com.mrphuc.drivetube.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Splits one long googlevideo download into fixed-size range requests.
 * A single open-ended request gets paced by YouTube to ~2x playback speed, which keeps
 * the radio on for the whole song; range-limited chunks are served at full speed, so a
 * song downloads in a few seconds and the modem can go back to sleep (less battery/heat).
 */
@OptIn(UnstableApi::class)
class ChunkedDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long = 2L * 1024 * 1024,
) : DataSource {

    class Factory(private val upstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource() = ChunkedDataSource(upstream.createDataSource())
    }

    private var spec: DataSpec? = null
    private var position = 0L
    private var end = 0L
    private var chunked = false

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val totalLength = dataSpec.uri.takeIf { it.path?.startsWith("/videoplayback") == true }
            ?.getQueryParameter("clen")?.toLongOrNull()
        if (totalLength == null) {
            chunked = false
            return upstream.open(dataSpec)
        }
        chunked = true
        spec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) totalLength
        else dataSpec.position + dataSpec.length
        openChunk()
        return end - dataSpec.position
    }

    private fun openChunk() {
        val s = spec!!
        upstream.open(
            s.buildUpon()
                .setPosition(position)
                .setLength(minOf(chunkSize, end - position))
                .build()
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunked) return upstream.read(buffer, offset, length)
        if (position >= end) return C.RESULT_END_OF_INPUT
        var read = upstream.read(buffer, offset, length)
        if (read == C.RESULT_END_OF_INPUT) {
            upstream.close()
            openChunk()
            read = upstream.read(buffer, offset, length)
        }
        if (read > 0) position += read
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        upstream.close()
        spec = null
    }
}
