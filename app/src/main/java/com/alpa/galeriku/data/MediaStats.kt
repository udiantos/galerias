package com.alpa.galeriku.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Satu segmen stack bar: Foto, Screenshot, GIF, atau Video. */
class StatSegment(val key: String, val label: String, val count: Int, val size: Long)

class FormatStat(val ext: String, val count: Int, val size: Long, val video: Boolean)

class FolderStat(val name: String, val count: Int, val size: Long)

/** Jumlah item pada satu bulan ([month] 1..12). */
class MonthStat(val year: Int, val month: Int, val count: Int)

/** Ringkasan seluruh foto dan video. Dihitung sekali dari daftar item, lalu dipakai halaman Ringkasan. */
class MediaStats(
    val count: Int,
    val size: Long,
    val photoCount: Int,
    val photoSize: Long,
    val videoCount: Int,
    val videoSize: Long,
    val videoDurationMs: Long,
    val segments: List<StatSegment>,
    val formats: List<FormatStat>,
    val folders: List<FolderStat>,
    val months: List<MonthStat>,
    val largest: List<MediaItem>,
    val bigVideoCount: Int,
    val bigVideoSize: Long,
    val screenshotCount: Int,
    val screenshotSize: Long,
    val waCount: Int,
    val waSize: Long,
    val notInAlbum: Int,
    val oldestMs: Long,
    val newestMs: Long,
    val busiestDay: LocalDate?,
    val busiestDayCount: Int,
    val topResolution: String?,
) {
    companion object {
        const val BIG_VIDEO_BYTES = 100L * 1024 * 1024

        fun isScreenshot(m: MediaItem): Boolean =
            m.folder.contains("screenshot", ignoreCase = true) ||
                m.relativePath.contains("screenshot", ignoreCase = true) ||
                m.name.startsWith("Screenshot", ignoreCase = true)

        fun isWhatsApp(m: MediaItem): Boolean =
            m.relativePath.contains("whatsapp", ignoreCase = true) ||
                m.folder.contains("whatsapp", ignoreCase = true)

        fun bigVideos(items: List<MediaItem>): List<MediaItem> =
            items.filter { it.isVideo && it.size >= BIG_VIDEO_BYTES }

        fun screenshots(items: List<MediaItem>): List<MediaItem> =
            items.filter { !it.isVideo && FileKinds.extOf(it.name) != "gif" && isScreenshot(it) }

        /** [albumIds] = id media yang sudah masuk album buatan sendiri. */
        fun compute(items: List<MediaItem>, albumIds: Set<Long>): MediaStats {
            var size = 0L
            var photoCount = 0
            var photoSize = 0L
            var videoCount = 0
            var videoSize = 0L
            var videoDur = 0L
            var shotCount = 0
            var shotSize = 0L
            var gifCount = 0
            var gifSize = 0L
            var bigCount = 0
            var bigSize = 0L
            var waCount = 0
            var waSize = 0L
            var notInAlbum = 0
            var oldest = Long.MAX_VALUE
            var newest = 0L
            var topPixels = 0L
            var topRes: String? = null

            val formats = HashMap<String, LongArray>() // [jumlah, ukuran, video(1/0)]
            val folders = HashMap<String, LongArray>() // [jumlah, ukuran]
            val monthCounts = HashMap<Int, Int>()
            val dayCounts = HashMap<Long, Int>()
            val zone = ZoneId.systemDefault()

            for (m in items) {
                size += m.size
                if (m.isVideo) {
                    videoCount++
                    videoSize += m.size
                    videoDur += m.durationMs
                    if (m.size >= BIG_VIDEO_BYTES) {
                        bigCount++
                        bigSize += m.size
                    }
                } else {
                    photoCount++
                    photoSize += m.size
                    val ext = FileKinds.extOf(m.name)
                    if (ext == "gif") {
                        gifCount++
                        gifSize += m.size
                    } else if (isScreenshot(m)) {
                        shotCount++
                        shotSize += m.size
                    }
                }
                if (isWhatsApp(m)) {
                    waCount++
                    waSize += m.size
                }
                if (m.id !in albumIds) notInAlbum++

                val ext = FileKinds.extOf(m.name).ifEmpty { "?" }
                val f = formats.getOrPut(ext) { longArrayOf(0, 0, if (m.isVideo) 1 else 0) }
                f[0]++
                f[1] += m.size

                val folder = m.folder.ifBlank { "Lainnya" }
                val g = folders.getOrPut(folder) { LongArray(2) }
                g[0]++
                g[1] += m.size

                if (m.takenMs > 0) {
                    if (m.takenMs < oldest) oldest = m.takenMs
                    if (m.takenMs > newest) newest = m.takenMs
                    val d = Instant.ofEpochMilli(m.takenMs).atZone(zone).toLocalDate()
                    val mk = d.year * 12 + (d.monthValue - 1)
                    monthCounts[mk] = (monthCounts[mk] ?: 0) + 1
                    val dk = d.toEpochDay()
                    dayCounts[dk] = (dayCounts[dk] ?: 0) + 1
                }

                val px = m.width.toLong() * m.height
                if (px > topPixels) {
                    topPixels = px
                    topRes = "${m.width} × ${m.height}"
                }
            }

            val segments = listOf(
                StatSegment("photo", "Foto", photoCount - shotCount - gifCount, photoSize - shotSize - gifSize),
                StatSegment("shot", "Screenshot", shotCount, shotSize),
                StatSegment("gif", "GIF dan animasi", gifCount, gifSize),
                StatSegment("video", "Video", videoCount, videoSize),
            )

            // 12 bulan terakhir, berakhir di bulan ini.
            val now = LocalDate.now(zone)
            val nowKey = now.year * 12 + (now.monthValue - 1)
            val months = (nowKey - 11..nowKey).map { k ->
                MonthStat(k / 12, k % 12 + 1, monthCounts[k] ?: 0)
            }

            val busiest = dayCounts.maxByOrNull { it.value }

            return MediaStats(
                count = items.size,
                size = size,
                photoCount = photoCount,
                photoSize = photoSize,
                videoCount = videoCount,
                videoSize = videoSize,
                videoDurationMs = videoDur,
                segments = segments,
                formats = formats.map { (k, v) -> FormatStat(k, v[0].toInt(), v[1], v[2] == 1L) }
                    .sortedByDescending { it.size },
                folders = folders.map { (k, v) -> FolderStat(k, v[0].toInt(), v[1]) }
                    .sortedByDescending { it.size },
                months = months,
                largest = items.sortedByDescending { it.size }.take(5),
                bigVideoCount = bigCount,
                bigVideoSize = bigSize,
                screenshotCount = shotCount,
                screenshotSize = shotSize,
                waCount = waCount,
                waSize = waSize,
                notInAlbum = notInAlbum,
                oldestMs = if (oldest == Long.MAX_VALUE) 0L else oldest,
                newestMs = newest,
                busiestDay = busiest?.let { LocalDate.ofEpochDay(it.key) },
                busiestDayCount = busiest?.value ?: 0,
                topResolution = topRes,
            )
        }
    }
}
