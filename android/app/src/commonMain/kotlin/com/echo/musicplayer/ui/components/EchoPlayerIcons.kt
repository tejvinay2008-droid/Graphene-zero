package com.echo.musicplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echo.musicplayer.ui.image.ArtworkImageDecoder

/**
 * Exact Custom Player Icons decoded directly from the user-provided PNG assets
 * matching player_5.png and target Figma specifications.
 */
object EchoPlayerIcons {

    private const val ADD_TO_PLAYLIST_B64 =
        "iVBORw0KGgoAAAANSUhEUgAAACQAAAAkCAYAAADhAJiYAAACeUlEQVR4AeyW3XHTQBCAd08ZeOAB00GoANOBqYA4TuRfhqgDpQI7FdipwM44kkf+SejAoYKECnAHeHjgQRAte5rIURhbf3PS5IGbW51Gu9r9tJJuV0CCcT2Z7C8unf7Cdr4vLIdUyZU1/TG3p8sr2/kcYMQCSRjytFtAMIFgHxQOAiohUYUIRjPL6UnXsUBEYkl8ozTOUxikOxtPKrzuDjMfOwdMrzQru6MBoKZ1I4FQwDsocPDrK0cCAVBh2Xl47lIM0INZgUseQCsCNAHxS5bnUA7kAZlHbf281tKrCLhOC6UcSEOxgeDtYnOeFEwkNSzKTnAZ6M0t53ZxaZtFBY2KIzPURYAygfgYZbhbRyuAsDxa8r7yjw5jX6EEevSQ7mztut7bWrvxRA5b+tfAzWGn8eGpXn8T9/dlBiKAVdNocgaC8MlWQXADESMzEPJrXthOf8YFMSzD4bAUxJtaVjmsm1qTE0IyA/22NTOQ74zAFEIsw/L65atN/dNg7zqs00AMKaaFEb7jZ3T4DxT3MpRniMvFgQwqW19eU7cvyoGAP/Q5N+5+H85Eaad6ICbgHbrCmdr8/nwp8cwFKHH0LYaRQALE3ZZ7crtEAHciyvsf7/5blF61DoGigY4/NW94Z71QHXiHv5Xr0llkhuSN2u8XJiAMIN+xugesymIdC1Q1qutaq36KiBVm6gHRSKEMCOHkp/vrvd7W/e81Fogh/Cn7nFq7flbrNAyFcnrUql8YhrH2g/AhMRDbFjKfMRBipp1Vddpkhvw2FLkDlDVItThj2y+2ScGFR3QeGMsapFr2hNYP/CdZxXGnMeA09djYzxSvqucojcO/AAAA//8Uy/nNAAAABklEQVQDADOXyKqZgIXkAAAAAElFTkSuQmCC"

    private const val LYRICS_B64 =
        "iVBORw0KGgoAAAANSUhEUgAAACQAAAAkCAYAAADhAJiYAAADhklEQVR4AcRXXVIaQRDuHhPLpCpVeAOOoDfA5zxEJCIIRvYE0ROIJxBPwFYpIChiTqCeIN5AcoJQPhgDYTo9uMDsws6yiNi1vTM9093zzV/3roA3oEalEr0sV+/rpSq5+LS8NwDUKBYjjWIlOis2zVNKsUsEUfASLhz0AF2WagW5+PG3XBT3s2K1AtWT8rp3zAC5JXjJ8gT0PUAxdDfxCrwTC0WmSIBxE4hsxV3AuECE3QCDl3RHPi1+MPogenYim7IUJzPJO6Fm8pIRA20JW4E6mkLvDGnyrKvNTkfehnH6eoAQrh7aj6tpK918c0AEcJfY3opblhVquxRw4wp1u9JagndREwvAVUC8Ao06bRnXRDg/qcTqpVrxolT9eVGuXSNiTO/X60IX3HWyk9/S9udM4peJ4+pm/H1vDW3J1repfnq2J4S4BqAcAqwgUYxv1jSAYHJaehrEmnabDvuGKkXw6h315UlKwwrhOkfb3cYE6aRLIu8M1tRXR8qFUGCUD6FePhwhAnuSVIL0HFx5Kzw3isKmDjABYpzY4j2/CWJW7D2IMADU2y4ITyZAzUQmubyRTa0FsZRybWTop6WJrjxPwqVnAmSPDOLTsLmTvlFdBLiiSsVxK64GGqyYahvHBNCzBYd8AZEhVji2g+LikNo7KwgQ1bO7JDoeKI2tYKvTph96ly8gPjcxvmX8VVcr1jmomVgILDpOXdl9M5sqIKJrBRy9XkEg8/qtVI2+gFQn3zL+qqMccFAzMQFFlP4zI+s/19R7Yzu5BggFcBG2/slu/GsmNbKCRkDsI88zjOkMnjTBOq4HORrX+dtYb+S8ts+Jdln5UWkowZdla2fblW76+gZAZCcyW4c8w1udBacJBFQHtu9jtMSFI95u14eZSrTKj0pDowbDFn9ABGMHdW4PBBFvt31equaD9Lz9/oAQc5dnZ18antShfgjIdWa8LocyOz9Ql2HYElxjG1+lCHXxyps6GEzIHwLKnfPnh+8ong4TII/q9CKHBdd5MnmaCyAGoIUFlgzPfAARBKYQcGgSQI7q9IVE8I3W4KE5ACJ7M5Ny5SsPBpf4uoCICg/tP/uuEQMEX0ACcE+F+mmYbVcf2o/L/Hu8ryJ0AAZXt3BJQyHPfxPHKtRPw2x7FxZIf+hxgPIqh/UV5l0K1BMl7/lbglGTF12Szn8UZ/dsKtQBVA5mzf8BAAD//2HDBXcAAAAGSURBVAMAOkgpYSmOYfYAAAAASUVORK5CYII="

    private const val PLAYER_QUEUE_B64 =
        "iVBORw0KGgoAAAANSUhEUgAAACYAAAAmCAYAAACoPemuAAABoElEQVR4AeyX7U3DMBCG74zED351BEYIG7Qb8KEC5UOIDWACygTtBgXRNqQ0ygiBCVihI/CXiPqwixCRklI7tpNUqpW3cqOz7/H5lZOwcBRQyboDhcYUYioJ2YDpll2pYgj4oTuxabwSGAH1RWDXNJnOeJFPLfzg/OSeE91iSdVTBpP47YvT/mcy3xP9mZDTSwtMknSuO7Mk4S1EfJX/XUkbTIJIuMOz45YY7Mx3Ym6Zqphc+s4ITC7Hle+MwSSc3FrbvrMC9gtn03fWwCTcQow/ouZZFw6D3nQ8idOyCvby5DeJb70TUGMBqfiDDD0kaqZlDSwcPt8wxmJdqGXsxmDRYNCYjoMHQOwtS1LkvhFY5Pu7tL0TI8FVkeT/jSkM9ucn8MBBKwRm209569ICc+UnIzCXfioOhuj9nE/gxE+Q09S2kmifNA/NnFxat9TAtKa0E1wNmAJ7rcG6YgGliXP+JvKtvNiR+CwrU+3LjtJHTK23cmVZqwhYn4pFo4mXfsUtow8EmSdKpmJffN5Iv+KW0aecp0oGDGrSNmC6G/ENAAD//w8CZ6gAAAAGSURBVAMABwaky+nlTbAAAAAASUVORK5CYII="

    private const val REPEAT_SHUFFLE_B64 =
        "iVBORw0KGgoAAAANSUhEUgAAACYAAAAkCAYAAADl9UilAAACpklEQVR4AeyXXW7aQBDHZ9eRKvWJI9AblBvADSAQcGKqwAlCTwA5QegJaEQMMQScngB6AtITlN4A9aFSLeHpDCrInwlSWJuHrPwHz+x656fdwcxKSLhNB9blyDQ/vhQ2cTBEyGpwspjcDVrPwSUOtoMR2s3YtDo7O3CTHhiBUPD2w2A0s4fDLJm+i/p8duKGQMwjyhDcDmzcH+YnpmVPBtZPlRIgQrmFlHeuKxdWf1DcrswGjIA6UsoZOYtAg1QKATMUJ+rKnEjN3uadtM0R/3TbUSPT8NFKtSfmfU+6AEcD9X8hlo6D11IA5OFIGiLOfzt/cufN86UM7jkCPAkh8qoEgF8hqiF2K3W90Gw2V9xNW8pfHiGuTi+q31UJQCzB18SKFqdVruufve4wmLdX/f1yDVCoGPqXYKjUwJBSxnHcQtWoPgWh2E4HjPPJqG2SnCGiJFFAI6Bu1MBD+WiVboP5FDW3rFzUbr06M/RvUQMP5eNXwT5zpbOVe5C9ge2xSL4he61YVCHnm+WVxkPfKo7MYcOrF8Gm5qhLtdLlK2M/+7jUxJUGsueVjHuCV2lqWgv6u7iKG6PSHwlmU43G5S69nblWUxk/du4Q2OTuvkVAMy53Y59KoMMHxvkEQtzQ9gXKX5Ed05lAlQAhEA9gA2b3epkpHaMIKCafsMFngoOJzhfeuShuMGVWkpMc371fUPV4NJUsAM6l62rttPMJAk1o0JFlo9qk/ewE+tI0O6e6/oOYAEpG7RpdKAkQm3o7TMV+pJJYpeCRzxllYgFqGzD6hsqn2uNfZ52jewKgT9+F3bKhf1CrWonPGduwOzB2cK1EhVyByOdspykfGIMwHJEXqCPVvKP4jBMW552L6DtShUep88SCccizut6VIHLrtfuL7ST1DwAA//9Dp2bcAAAABklEQVQDABy/Deh50C5jAAAAAElFTkSuQmCC"

    private const val LYRICS_NOTE_SPARKLE_B64 =
        "iVBORw0KGgoAAAANSUhEUgAAACoAAAAkCAYAAAD/yagrAAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAHGSURBVFhH7ZjdTQMxEITTEXRAB9ABdEAJpAPoIG9+8MNCBaSD0AF0QAmR0Ei+6G5ufLZj388DI40U5bz2R7zr9bHbLShzfm/On835b362GZnzdwGy8yuP2YTM+WcC/eExmxDACBS+53Grypx/F5DwL49dRSEvTwJwAIu04NhFFKpbbXXKR55rNpnzTwKgxPPBmvO3vc9c3aU+DWevVAD6CDl2pmepvIwZc9WfBIncexHjkQax8X0fUHgcf5XM+TexAFtWbwL2kcdXqdviDB8VcCR+tAvVEovk+PJrobfTs3kuJgIix5fOIy4lh+EKjSQgUkZeDm5IvdNgvtYpQNjIQVP5uagEGPyJgmh2tLQQA/JzJXSs0BhwTqKYHsJ3yNc9j28iAk0WQs65yzFNVALaezeaNMc1USHoCEqZ45ooFzQU1whKmWOvUkh4FAAKgRefAsX4EZQyxxYr45o2BcqtMua6Qz9x0+k8BcqtMmbj2GwVbFsUFMr8Y284Llvm/JeYUHkSFErA1l3vxIQxJ0GhsEN9YLTc+nYbudwqr/t/o3A7Zyjl+hewGiHBBRR7npt5qfD6IOC2BdlXKIQuZ1EQdZX6r43pD84dPmmuIlLbAAAAAElFTkSuQmCC"

    private fun decodeBase64(base64: String): ByteArray {
        val clean = base64.replace("\n", "").replace("\r", "").trim()
        val table = IntArray(128) { -1 }
        for (i in 'A'..'Z') table[i.code] = i.code - 'A'.code
        for (i in 'a'..'z') table[i.code] = i.code - 'a'.code + 26
        for (i in '0'..'9') table[i.code] = i.code - '0'.code + 52
        table['+'.code] = 62
        table['/'.code] = 63

        val len = clean.length
        var pad = 0
        if (len > 0 && clean[len - 1] == '=') pad++
        if (len > 1 && clean[len - 2] == '=') pad++
        val outLen = ((len * 6) / 8) - pad
        val out = ByteArray(kotlin.math.max(0, outLen))
        var bIdx = 0
        var buf = 0
        var bits = 0
        for (i in 0 until len) {
            val c = clean[i]
            if (c == '=') break
            val v = if (c.code < 128) table[c.code] else -1
            if (v < 0) continue
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                if (bIdx < outLen) {
                    out[bIdx++] = ((buf shr bits) and 0xFF).toByte()
                }
            }
        }
        return out
    }

    val addToPlaylistBitmap: ImageBitmap? by lazy {
        try {
            ArtworkImageDecoder.decode(decodeBase64(ADD_TO_PLAYLIST_B64))
        } catch (_: Throwable) { null }
    }

    val lyricsBitmap: ImageBitmap? by lazy {
        try {
            ArtworkImageDecoder.decode(decodeBase64(LYRICS_B64))
        } catch (_: Throwable) { null }
    }

    val playerQueueBitmap: ImageBitmap? by lazy {
        try {
            ArtworkImageDecoder.decode(decodeBase64(PLAYER_QUEUE_B64))
        } catch (_: Throwable) { null }
    }

    val repeatShuffleBitmap: ImageBitmap? by lazy {
        try {
            ArtworkImageDecoder.decode(decodeBase64(REPEAT_SHUFFLE_B64))
        } catch (_: Throwable) { null }
    }

    val lyricsNoteSparkleBitmap: ImageBitmap? by lazy {
        try {
            ArtworkImageDecoder.decode(decodeBase64(LYRICS_NOTE_SPARKLE_B64))
        } catch (_: Throwable) { null }
    }
}

/**
 * Reusable Player Icon component that renders the custom target Figma bitmap asset
 * with tinting, or falls back to an ImageVector.
 */
@Composable
fun EchoPlayerIcon(
    bitmap: ImageBitmap?,
    fallbackVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp
) {
    if (bitmap != null) {
        Image(
            painter = BitmapPainter(bitmap),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tint),
            modifier = modifier.size(size)
        )
    } else {
        Icon(
            imageVector = fallbackVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.size(size)
        )
    }
}

/**
 * Crescent moon with tucked "z" matching image_47a507.png.
 */
@Composable
fun EchoSleepMoonZIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val mainCircle = Path().apply {
            addOval(Rect(Offset(3f * s, 4f * s), Size(16f * s, 16f * s)))
        }
        val cutoutCircle = Path().apply {
            addOval(Rect(Offset(8.8f * s, 2.5f * s), Size(13.5f * s, 13.5f * s)))
        }
        val crescent = Path.combine(PathOperation.Difference, mainCircle, cutoutCircle)
        drawPath(path = crescent, color = tint, style = Fill)

        // Small crisp "z" in the upper-right
        val stroke = 2.0f * s
        drawLine(tint, Offset(14.5f * s, 5.2f * s), Offset(19.5f * s, 5.2f * s), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(19.5f * s, 5.2f * s), Offset(14.5f * s, 10.2f * s), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(14.5f * s, 10.2f * s), Offset(19.5f * s, 10.2f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/**
 * Filled rounded square with diagonal pencil cutout matching image_47a507.png.
 */
@Composable
fun EchoEditSquareIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val squarePath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 3f * s,
                    top = 3f * s,
                    right = 21f * s,
                    bottom = 21f * s,
                    cornerRadius = CornerRadius(5.5f * s, 5.5f * s)
                )
            )
        }
        val pencilCutout = Path().apply {
            // Diagonal pencil body + bottom-left tip
            moveTo(9.4f * s, 12.8f * s)
            lineTo(15.2f * s, 7.0f * s)
            lineTo(17.2f * s, 9.0f * s)
            lineTo(11.4f * s, 14.8f * s)
            lineTo(7.3f * s, 16.7f * s)
            close()
        }
        val result = Path.combine(PathOperation.Difference, squarePath, pencilCutout)
        drawPath(path = result, color = tint, style = Fill)
    }
}

/**
 * Circled horizontal three-dots icon matching image_47a507.png.
 */
@Composable
fun EchoCircledMoreIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        drawCircle(
            color = tint,
            radius = 9.5f * s,
            center = Offset(12f * s, 12f * s),
            style = Stroke(width = 1.6f * s)
        )
        val dotR = 1.35f * s
        drawCircle(color = tint, radius = dotR, center = Offset(7.8f * s, 12f * s))
        drawCircle(color = tint, radius = dotR, center = Offset(12f * s, 12f * s))
        drawCircle(color = tint, radius = dotR, center = Offset(16.2f * s, 12f * s))
    }
}

/**
 * Chunky Previous icon matching image_47a507.png.
 */
@Composable
fun EchoSkipPreviousIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3f * s, 3f * s),
            size = Size(3.6f * s, 18f * s),
            cornerRadius = CornerRadius(1.8f * s, 1.8f * s)
        )
        val tri = Path().apply {
            moveTo(9f * s, 12f * s)
            lineTo(20f * s, 4.5f * s)
            lineTo(20f * s, 19.5f * s)
            close()
        }
        drawPath(path = tri, color = tint, style = Fill)
        drawPath(path = tri, color = tint, style = Stroke(width = 2.2f * s, join = StrokeJoin.Round))
    }
}

/**
 * Chunky rounded Pause bars matching image_47a507.png.
 */
@Composable
fun EchoPauseIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(4.8f * s, 2.5f * s),
            size = Size(4.8f * s, 19f * s),
            cornerRadius = CornerRadius(2.4f * s, 2.4f * s)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(14.4f * s, 2.5f * s),
            size = Size(4.8f * s, 19f * s),
            cornerRadius = CornerRadius(2.4f * s, 2.4f * s)
        )
    }
}

/**
 * Chunky rounded Play triangle matching image_47a507.png.
 */
@Composable
fun EchoPlayIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val tri = Path().apply {
            moveTo(6f * s, 3.5f * s)
            lineTo(19.5f * s, 12f * s)
            lineTo(6f * s, 20.5f * s)
            close()
        }
        drawPath(path = tri, color = tint, style = Fill)
        drawPath(path = tri, color = tint, style = Stroke(width = 2.4f * s, join = StrokeJoin.Round))
    }
}

/**
 * Chunky Next icon matching image_47a507.png.
 */
@Composable
fun EchoSkipNextIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val tri = Path().apply {
            moveTo(4f * s, 4.5f * s)
            lineTo(15f * s, 12f * s)
            lineTo(4f * s, 19.5f * s)
            close()
        }
        drawPath(path = tri, color = tint, style = Fill)
        drawPath(path = tri, color = tint, style = Stroke(width = 2.2f * s, join = StrokeJoin.Round))
        drawRoundRect(
            color = tint,
            topLeft = Offset(17.4f * s, 3f * s),
            size = Size(3.6f * s, 18f * s),
            cornerRadius = CornerRadius(1.8f * s, 1.8f * s)
        )
    }
}

/**
 * Custom Figma magnifying glass search icon with inner top reflection curve (Group.svg).
 */
@Composable
fun EchoSearchLensIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 29.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 24f
        val lensCenter = Offset(10.5f * s, 10.5f * s)
        val lensRadius = 7.2f * s

        // Outer lens ring
        drawCircle(
            color = tint,
            radius = lensRadius,
            center = lensCenter,
            style = Stroke(width = 1.9f * s)
        )

        // Inner curved reflection arc at top of lens matching Group.svg
        val arcRadius = 4.3f * s
        drawArc(
            color = tint,
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(lensCenter.x - arcRadius, lensCenter.y - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = 2.1f * s, cap = StrokeCap.Round)
        )

        // Bottom-right diagonal handle
        val handleStartOffset = lensRadius * 0.7071f
        drawLine(
            color = tint,
            start = Offset(lensCenter.x + handleStartOffset, lensCenter.y + handleStartOffset),
            end = Offset(20.6f * s, 20.6f * s),
            strokeWidth = 2.1f * s,
            cap = StrokeCap.Round
        )
    }
}
