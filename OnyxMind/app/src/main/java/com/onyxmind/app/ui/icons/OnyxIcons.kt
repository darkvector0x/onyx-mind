package com.onyxmind.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lucide icon paths, ISC License. See licenses/Lucide-LICENSE.txt.
 */
object OnyxIcons {
    val Check: ImageVector = onyxIcon("Check") {
        lucidePath("M20 6 9 17l-5-5")
    }
    val CheckCircle: ImageVector = onyxIcon("CheckCircle") {
        lucidePath("M22 12 A10 10 0 1 1 2 12 A10 10 0 1 1 22 12 Z")
        lucidePath("m16 9-5.5 5.5L8 12")
    }
    val AlertTriangle: ImageVector = onyxIcon("AlertTriangle") {
        lucidePath("m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3")
        lucidePath("M12 9v4")
        lucidePath("M12 17h.01")
    }
    val LockKeyhole: ImageVector = onyxIcon("LockKeyhole") {
        lucidePath("M13 16 A1 1 0 1 1 11 16 A1 1 0 1 1 13 16 Z")
        lucidePath("M5 10 H19 A2 2 0 0 1 21 12 V20 A2 2 0 0 1 19 22 H5 A2 2 0 0 1 3 20 V12 A2 2 0 0 1 5 10 Z")
        lucidePath("M7 10V7a5 5 0 0 1 10 0v3")
    }
    val WifiOff: ImageVector = onyxIcon("WifiOff") {
        lucidePath("M12 20h.01")
        lucidePath("M8.5 16.429a5 5 0 0 1 7 0")
        lucidePath("M5 12.859a10 10 0 0 1 5.17-2.69")
        lucidePath("M19 12.859a10 10 0 0 0-2.007-1.523")
        lucidePath("M2 8.82a15 15 0 0 1 4.177-2.643")
        lucidePath("M22 8.82a15 15 0 0 0-11.288-3.764")
        lucidePath("m2 2 20 20")
    }
    val ShieldCheck: ImageVector = onyxIcon("ShieldCheck") {
        lucidePath("M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z")
        lucidePath("m9 12 2 2 4-4")
    }
    val ChevronLeft: ImageVector = onyxIcon("ChevronLeft") {
        lucidePath("m15 18-6-6 6-6")
    }
    val ChevronRight: ImageVector = onyxIcon("ChevronRight") {
        lucidePath("m9 18 6-6-6-6")
    }
    val Close: ImageVector = onyxIcon("Close") {
        lucidePath("M18 6 6 18")
        lucidePath("m6 6 12 12")
    }
    val ArrowDown: ImageVector = onyxIcon("ArrowDown") {
        lucidePath("M12 5v14")
        lucidePath("m19 12-7 7-7-7")
    }
    val Square: ImageVector = onyxIcon("Square") {
        lucidePath("M5 3 H19 A2 2 0 0 1 21 5 V19 A2 2 0 0 1 19 21 H5 A2 2 0 0 1 3 19 V5 A2 2 0 0 1 5 3 Z")
    }
    val MoreHorizontal: ImageVector = onyxIcon("MoreHorizontal") {
        lucidePath("M13 12 A1 1 0 1 1 11 12 A1 1 0 1 1 13 12 Z")
        lucidePath("M20 12 A1 1 0 1 1 18 12 A1 1 0 1 1 20 12 Z")
        lucidePath("M6 12 A1 1 0 1 1 4 12 A1 1 0 1 1 6 12 Z")
    }
    val Home: ImageVector = onyxIcon("Home") {
        lucidePath("M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8")
        lucidePath("M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    }
    val Layers: ImageVector = onyxIcon("Layers") {
        lucidePath("M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z")
        lucidePath("M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12")
        lucidePath("M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17")
    }
    val MessageCircle: ImageVector = onyxIcon("MessageCircle") {
        lucidePath("M2.992 16.342a2 2 0 0 1 .094 1.167l-1.065 3.29a1 1 0 0 0 1.236 1.168l3.413-.998a2 2 0 0 1 1.099.092 10 10 0 1 0-4.777-4.719")
    }
    val Settings: ImageVector = onyxIcon("Settings") {
        lucidePath("M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915")
        lucidePath("M15 12 A3 3 0 1 1 9 12 A3 3 0 1 1 15 12 Z")
    }
    val Upload: ImageVector = onyxIcon("Upload") {
        lucidePath("M12 3v12")
        lucidePath("m17 8-5-5-5 5")
        lucidePath("M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4")
    }
    val FileUp: ImageVector = onyxIcon("FileUp") {
        lucidePath("M6 22a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2z")
        lucidePath("M14 2v5a1 1 0 0 0 1 1h5")
        lucidePath("M12 12v6")
        lucidePath("m15 15-3-3-3 3")
    }
    val Cpu: ImageVector = onyxIcon("Cpu") {
        lucidePath("M12 20v2M12 2v2M17 20v2M17 2v2M2 12h2M2 17h2M2 7h2M20 12h2M20 17h2M20 7h2M7 20v2M7 2v2")
        lucidePath("M6 4 H18 A2 2 0 0 1 20 6 V18 A2 2 0 0 1 18 20 H6 A2 2 0 0 1 4 18 V6 A2 2 0 0 1 6 4 Z")
        lucidePath("M9 8 H15 A1 1 0 0 1 16 9 V15 A1 1 0 0 1 15 16 H9 A1 1 0 0 1 8 15 V9 A1 1 0 0 1 9 8 Z")
    }
    val HardDrive: ImageVector = onyxIcon("HardDrive") {
        lucidePath("M10 16h.01")
        lucidePath("M2.212 11.577a2 2 0 0 0-.212.896V18a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-5.527a2 2 0 0 0-.212-.896L18.55 5.11A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z")
        lucidePath("M21.946 12.013H2.054")
        lucidePath("M6 16h.01")
    }
    val Download: ImageVector = onyxIcon("Download") {
        lucidePath("M12 15V3")
        lucidePath("M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4")
        lucidePath("m7 10 5 5 5-5")
    }
    val Plus: ImageVector = onyxIcon("Plus") {
        lucidePath("M5 12h14M12 5v14")
    }
    val History: ImageVector = onyxIcon("History") {
        lucidePath("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8")
        lucidePath("M3 3v5h5")
        lucidePath("M12 7v5l4 2")
    }
    val Send: ImageVector = onyxIcon("Send") {
        lucidePath("M14.536 21.686a.5.5 0 0 0 .937-.024l6.5-19a.496.496 0 0 0-.635-.635l-19 6.5a.5.5 0 0 0-.024.937l7.93 3.18a2 2 0 0 1 1.112 1.11z")
        lucidePath("m21.854 2.147-10.94 10.939")
    }
    val Database: ImageVector = onyxIcon("Database") {
        lucidePath("M12 2 C16.97 2 21 3.34 21 5 C21 6.66 16.97 8 12 8 C7.03 8 3 6.66 3 5 C3 3.34 7.03 2 12 2 Z")
        lucidePath("M3 5V19A9 3 0 0 0 21 19V5")
        lucidePath("M3 12A9 3 0 0 0 21 12")
    }
    val Zap: ImageVector = onyxIcon("Zap") {
        lucidePath("M15.914 4a1.5 1.5 0 00-2.474-1.561l-9 9A1.5 1.5 0 005.5 14h4.002a.5.5 0 01.471.666L8.086 20a1.5 1.5 0 002.475 1.56l9-9A1.5 1.5 0 0018.5 10h-3.997a.5.5 0 01-.472-.667z")
    }
}

private fun onyxIcon(
    name: String,
    builder: ImageVector.Builder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply(builder).build()

private fun ImageVector.Builder.lucidePath(data: String) {
    path(
        pathData = PathData(data),
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
    )
}
