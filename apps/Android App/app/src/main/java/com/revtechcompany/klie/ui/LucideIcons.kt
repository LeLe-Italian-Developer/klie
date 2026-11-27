package com.revtechcompany.klie.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Pure Kotlin Lucide vector icons matching official Lucide stroked paths.
 */
object LucideIcons {
    private fun buildLucide(name: String, pathData: String): ImageVector {
        val nodes = PathParser().parsePathString(pathData).toNodes()
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = nodes,
            stroke = SolidColor(Color.White),
            strokeAlpha = 1f,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            strokeLineMiter = 4f
        ).build()
    }

    private const val ArrowLeftPath = "M19 12H5 M12 19l-7-7 7-7"
    val ArrowLeft: ImageVector by lazy { buildLucide("LucideArrowLeft", ArrowLeftPath) }

    private const val ArrowRightPath = "M5 12h14 M12 5l7 7-7 7"
    val ArrowRight: ImageVector by lazy { buildLucide("LucideArrowRight", ArrowRightPath) }

    private const val ArrowUpPath = "M12 19V5 M5 12l7-7 7 7"
    val ArrowUp: ImageVector by lazy { buildLucide("LucideArrowUp", ArrowUpPath) }

    private const val ArrowUpRightPath = "M7 17L17 7 M7 7h10v10"
    val ArrowUpRight: ImageVector by lazy { buildLucide("LucideArrowUpRight", ArrowUpRightPath) }

    private const val AutoAwesomePath = "M12 2l2.4 7.2L22 12l-7.6 2.8L12 22l-2.4-7.2L2 12l7.6-2.8z"
    val AutoAwesome: ImageVector by lazy { buildLucide("LucideAutoAwesome", AutoAwesomePath) }

    private const val CameraPath = "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z M12 13a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"
    val Camera: ImageVector by lazy { buildLucide("LucideCamera", CameraPath) }

    private const val CheckPath = "M20 6L9 17l-5-5"
    val Check: ImageVector by lazy { buildLucide("LucideCheck", CheckPath) }

    private const val ChevronDownPath = "M6 9l6 6 6-6"
    val ChevronDown: ImageVector by lazy { buildLucide("LucideChevronDown", ChevronDownPath) }

    private const val ChevronRightPath = "M9 18l6-6-6-6"
    val ChevronRight: ImageVector by lazy { buildLucide("LucideChevronRight", ChevronRightPath) }

    private const val ChevronUpPath = "M18 15l-6-6-6 6"
    val ChevronUp: ImageVector by lazy { buildLucide("LucideChevronUp", ChevronUpPath) }

    private const val ClosePath = "M18 6L6 18 M6 6l12 12"
    val Close: ImageVector by lazy { buildLucide("LucideClose", ClosePath) }

    private const val CloudUploadPath = "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242 M12 12v9 M16 16l-4-4-4 4"
    val CloudUpload: ImageVector by lazy { buildLucide("LucideCloudUpload", CloudUploadPath) }

    private const val CompassPath = "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M16.24 7.76l-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12z"
    val Compass: ImageVector by lazy { buildLucide("LucideCompass", CompassPath) }

    private const val DownloadPath = "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4 M7 10l5 5 5-5 M12 15V3"
    val Download: ImageVector by lazy { buildLucide("LucideDownload", DownloadPath) }

    private const val EditPath = "M12 20h9 M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"
    val Edit: ImageVector by lazy { buildLucide("LucideEdit", EditPath) }

    private const val EyePath = "M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z"
    val Eye: ImageVector by lazy { buildLucide("LucideEye", EyePath) }

    private const val EyeOffPath = "M9.88 9.88a3 3 0 1 0 4.24 4.24 M10.73 5.08A10.43 10.43 0 0 1 12 5c7 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68 M6.61 6.61A13.526 13.526 0 0 0 2 12s3 7 10 7a9.74 9.74 0 0 0 5.39-1.61 M2 2l20 20"
    val EyeOff: ImageVector by lazy { buildLucide("LucideEyeOff", EyeOffPath) }

    private const val FlagPath = "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z M4 22v-7"
    val Flag: ImageVector by lazy { buildLucide("LucideFlag", FlagPath) }

    private const val FolderPath = "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 8 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"
    val Folder: ImageVector by lazy { buildLucide("LucideFolder", FolderPath) }

    private const val HomePath = "M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M9 22V12h6v10"
    val Home: ImageVector by lazy { buildLucide("LucideHome", HomePath) }

    private const val ImagePath = "M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2z M8.5 10a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3z M21 15l-5-5L5 21"
    val Image: ImageVector by lazy { buildLucide("LucideImage", ImagePath) }

    private const val KeyPath = "M21 2l-2 2m-1.5 1.5L10 13l-4 4-2-2-4 4 3 3 4-4 2 2 4-4 7.5-7.5z M15.5 7.5a1 1 0 1 1-2 0 1 1 0 0 1 2 0z"
    val Key: ImageVector by lazy { buildLucide("LucideKey", KeyPath) }

    private const val MessageSquarePath = "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"
    val MessageSquare: ImageVector by lazy { buildLucide("LucideMessageSquare", MessageSquarePath) }

    private const val MoonPath = "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"
    val Moon: ImageVector by lazy { buildLucide("LucideMoon", MoonPath) }

    private const val PlusPath = "M12 5v14 M5 12h14"
    val Plus: ImageVector by lazy { buildLucide("LucidePlus", PlusPath) }

    private const val RadioCheckedPath = "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8z"
    val RadioChecked: ImageVector by lazy { buildLucide("LucideRadioChecked", RadioCheckedPath) }

    private const val RadioUncheckedPath = "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z"
    val RadioUnchecked: ImageVector by lazy { buildLucide("LucideRadioUnchecked", RadioUncheckedPath) }

    private const val SearchPath = "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M21 21l-4.35-4.35"
    val Search: ImageVector by lazy { buildLucide("LucideSearch", SearchPath) }

    private const val SettingsPath = "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"
    val Settings: ImageVector by lazy { buildLucide("LucideSettings", SettingsPath) }

    private const val SlidersPath = "M4 21v-7 M4 10V3 M12 21v-9 M12 8V3 M20 21v-5 M20 12V3 M1 14h6 M9 8h6 M17 16h6"
    val Sliders: ImageVector by lazy { buildLucide("LucideSliders", SlidersPath) }

    private const val SparklesPath = "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z"
    val Sparkles: ImageVector by lazy { buildLucide("LucideSparkles", SparklesPath) }

    private const val StarPath = "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z"
    val Star: ImageVector by lazy { buildLucide("LucideStar", StarPath) }

    private const val SunPath = "M12 1v2 M12 21v2 M4.22 4.22l1.42 1.42 M18.36 18.36l1.42 1.42 M1 12h2 M21 12h2 M4.22 19.78l1.42-1.42 M18.36 5.64l1.42-1.42 M12 17a5 5 0 1 0 0-10 5 5 0 0 0 0 10z"
    val Sun: ImageVector by lazy { buildLucide("LucideSun", SunPath) }

    private const val TrashPath = "M3 6h18 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"
    val Trash: ImageVector by lazy { buildLucide("LucideTrash", TrashPath) }

    private const val UploadPath = "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4 M17 8l-5-5-5 5 M12 3v12"
    val Upload: ImageVector by lazy { buildLucide("LucideUpload", UploadPath) }

    private const val UserPath = "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2 M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z"
    val User: ImageVector by lazy { buildLucide("LucideUser", UserPath) }

    private const val UsersPath = "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M22 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75"
    val Users: ImageVector by lazy { buildLucide("LucideUsers", UsersPath) }

    private const val WifiOffPath = "M12 20h.01 M8.5 16.429a5 5 0 0 1 7 0 M5 12.859a10 10 0 0 1 5.17-2.69 M2 2l20 20 M19 12.859a10 10 0 0 0-2.007-1.523 M1 8.82a15 15 0 0 1 4.177-2.643 M23 8.82a15 15 0 0 0-6.177-2.643"
    val WifiOff: ImageVector by lazy { buildLucide("LucideWifiOff", WifiOffPath) }


    private const val LockPath = "M19 11H5a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7a2 2 0 0 0-2-2z M7 11V7a5 5 0 0 1 10 0v4"
    val Lock: ImageVector by lazy { buildLucide("LucideLock", LockPath) }

    private const val MapPinPath = "M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z M12 10a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"
    val MapPin: ImageVector by lazy { buildLucide("LucideMapPin", MapPinPath) }

    private const val BookmarkPath = "M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z"
    val Bookmark: ImageVector by lazy { buildLucide("LucideBookmark", BookmarkPath) }

    private const val AlertTrianglePath = "M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z M12 9v4 M12 17h.01"
    val AlertTriangle: ImageVector by lazy { buildLucide("LucideAlertTriangle", AlertTrianglePath) }
}
