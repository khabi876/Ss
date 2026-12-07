package com.example.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Consistent Lucide-style stroke icons (24dp viewport, 2f stroke, rounded caps & joins)
 * bundled directly in Kotlin without external Gradle dependencies.
 */
object LucideIcons {

    private fun lucideIcon(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = null,
            fillAlpha = 1f,
            stroke = SolidColor(Color.Black),
            strokeAlpha = 1f,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            strokeLineMiter = 4f,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathBuilder
        )
    }

    val ArrowLeft: ImageVector by lazy {
        lucideIcon("ArrowLeft", autoMirror = true) {
            strokePath {
                moveTo(19f, 12f)
                horizontalLineTo(5f)
                moveTo(12f, 19f)
                lineTo(5f, 12f)
                lineTo(12f, 5f)
            }
        }
    }

    val ArrowRight: ImageVector by lazy {
        lucideIcon("ArrowRight", autoMirror = true) {
            strokePath {
                moveTo(5f, 12f)
                horizontalLineTo(19f)
                moveTo(12f, 5f)
                lineTo(19f, 12f)
                lineTo(12f, 19f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lucideIcon("ChevronRight", autoMirror = true) {
            strokePath {
                moveTo(9f, 18f)
                lineTo(15f, 12f)
                lineTo(9f, 6f)
            }
        }
    }

    val GraduationCap: ImageVector by lazy {
        lucideIcon("GraduationCap") {
            strokePath {
                moveTo(22f, 10f)
                verticalLineTo(16f)
                moveTo(2f, 10f)
                lineTo(12f, 5f)
                lineTo(22f, 10f)
                lineTo(12f, 15f)
                close()
                moveTo(6f, 12f)
                verticalLineTo(17f)
                curveTo(6f, 18.66f, 8.69f, 20f, 12f, 20f)
                curveTo(15.31f, 20f, 18f, 18.66f, 18f, 17f)
                verticalLineTo(12f)
            }
        }
    }

    val ShieldCheck: ImageVector by lazy {
        lucideIcon("ShieldCheck") {
            strokePath {
                moveTo(12f, 22f)
                reflectiveCurveTo(20f, 18f, 20f, 12f)
                verticalLineTo(5f)
                lineTo(12f, 2f)
                lineTo(4f, 5f)
                verticalLineTo(12f)
                curveTo(4f, 18f, 12f, 22f, 12f, 22f)
                close()
                moveTo(9f, 12f)
                lineTo(11f, 14f)
                lineTo(15f, 10f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        lucideIcon("Lock") {
            strokePath {
                moveTo(5f, 11f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 13f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 20f)
                verticalLineTo(13f)
                arcTo(2f, 2f, 0f, false, true, 5f, 11f)
                close()
                moveTo(7f, 11f)
                verticalLineTo(7f)
                arcTo(5f, 5f, 0f, false, true, 17f, 7f)
                verticalLineTo(11f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        lucideIcon("Eye") {
            strokePath {
                moveTo(2f, 12f)
                reflectiveCurveTo(5.5f, 5f, 12f, 5f)
                reflectiveCurveTo(22f, 12f, 22f, 12f)
                reflectiveCurveTo(18.5f, 19f, 12f, 19f)
                reflectiveCurveTo(2f, 12f, 2f, 12f)
                close()
                moveTo(15f, 12f)
                arcTo(3f, 3f, 0f, true, true, 9f, 12f)
                arcTo(3f, 3f, 0f, true, true, 15f, 12f)
                close()
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        lucideIcon("EyeOff") {
            strokePath {
                moveTo(9.88f, 9.88f)
                arcTo(3f, 3f, 0f, true, false, 14.12f, 14.12f)
                moveTo(10.73f, 5.08f)
                arcTo(10.43f, 10.43f, 0f, false, true, 12f, 5f)
                curveTo(19f, 5f, 22f, 12f, 22f, 12f)
                arcTo(13.16f, 13.16f, 0f, false, true, 19.8f, 15.2f)
                moveTo(6.61f, 6.61f)
                arcTo(13.53f, 13.53f, 0f, false, false, 2f, 12f)
                reflectiveCurveTo(5.5f, 19f, 12f, 19f)
                arcTo(9.74f, 9.74f, 0f, false, false, 17.39f, 17.39f)
                moveTo(2f, 2f)
                lineTo(22f, 22f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        lucideIcon("Bell") {
            strokePath {
                moveTo(6f, 8f)
                arcTo(6f, 6f, 0f, false, true, 18f, 8f)
                curveTo(18f, 15f, 21f, 17f, 21f, 17f)
                horizontalLineTo(3f)
                reflectiveCurveTo(6f, 15f, 6f, 8f)
                moveTo(10.3f, 21f)
                arcTo(1.94f, 1.94f, 0f, false, false, 13.7f, 21f)
            }
        }
    }

    val BellRing: ImageVector by lazy {
        lucideIcon("BellRing") {
            strokePath {
                moveTo(6f, 8f)
                arcTo(6f, 6f, 0f, false, true, 18f, 8f)
                curveTo(18f, 15f, 21f, 17f, 21f, 17f)
                horizontalLineTo(3f)
                reflectiveCurveTo(6f, 15f, 6f, 8f)
                moveTo(10.3f, 21f)
                arcTo(1.94f, 1.94f, 0f, false, false, 13.7f, 21f)
                moveTo(4f, 2f)
                curveTo(2.5f, 3.6f, 1.7f, 5.7f, 1.6f, 8f)
                moveTo(20f, 2f)
                curveTo(21.5f, 3.6f, 22.3f, 5.7f, 22.4f, 8f)
            }
        }
    }

    val Megaphone: ImageVector by lazy {
        lucideIcon("Megaphone") {
            strokePath {
                moveTo(3f, 11f)
                lineTo(18f, 5f)
                verticalLineTo(19f)
                lineTo(3f, 13f)
                close()
                moveTo(11.6f, 16.8f)
                arcTo(3f, 3f, 0f, true, true, 5.8f, 14.5f)
            }
        }
    }

    val UserCheck: ImageVector by lazy {
        lucideIcon("UserCheck") {
            strokePath {
                moveTo(16f, 21f)
                verticalLineTo(19f)
                arcTo(4f, 4f, 0f, false, false, 12f, 15f)
                horizontalLineTo(6f)
                arcTo(4f, 4f, 0f, false, false, 2f, 19f)
                verticalLineTo(21f)
                moveTo(13f, 7f)
                arcTo(4f, 4f, 0f, true, true, 5f, 7f)
                arcTo(4f, 4f, 0f, true, true, 13f, 7f)
                close()
                moveTo(16f, 11f)
                lineTo(18f, 13f)
                lineTo(22f, 9f)
            }
        }
    }

    val NotebookPen: ImageVector by lazy {
        lucideIcon("NotebookPen") {
            strokePath {
                moveTo(13.4f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(12.6f)
                moveTo(2f, 6f)
                horizontalLineTo(4f)
                moveTo(2f, 10f)
                horizontalLineTo(4f)
                moveTo(2f, 14f)
                horizontalLineTo(4f)
                moveTo(2f, 18f)
                horizontalLineTo(4f)
                moveTo(21.38f, 3.62f)
                arcTo(1.5f, 1.5f, 0f, false, true, 21.38f, 5.74f)
                lineTo(14f, 13.12f)
                lineTo(11f, 14f)
                lineTo(11.88f, 11f)
                lineTo(19.26f, 3.62f)
                arcTo(1.5f, 1.5f, 0f, false, true, 21.38f, 3.62f)
                close()
            }
        }
    }

    val ClipboardList: ImageVector by lazy {
        lucideIcon("ClipboardList") {
            strokePath {
                moveTo(9f, 5f)
                horizontalLineTo(7f)
                arcTo(2f, 2f, 0f, false, false, 5f, 7f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, false, 7f, 21f)
                horizontalLineTo(17f)
                arcTo(2f, 2f, 0f, false, false, 19f, 19f)
                verticalLineTo(7f)
                arcTo(2f, 2f, 0f, false, false, 17f, 5f)
                horizontalLineTo(15f)
                moveTo(9f, 3f)
                horizontalLineTo(15f)
                arcTo(1f, 1f, 0f, false, true, 16f, 4f)
                verticalLineTo(6f)
                arcTo(1f, 1f, 0f, false, true, 15f, 7f)
                horizontalLineTo(9f)
                arcTo(1f, 1f, 0f, false, true, 8f, 6f)
                verticalLineTo(4f)
                arcTo(1f, 1f, 0f, false, true, 9f, 3f)
                close()
                moveTo(9f, 12f)
                horizontalLineTo(15f)
                moveTo(9f, 16f)
                horizontalLineTo(13f)
            }
        }
    }

    val BookOpen: ImageVector by lazy {
        lucideIcon("BookOpen") {
            strokePath {
                moveTo(2f, 3f)
                horizontalLineTo(8f)
                arcTo(4f, 4f, 0f, false, true, 12f, 7f)
                verticalLineTo(21f)
                arcTo(3f, 3f, 0f, false, false, 9f, 18f)
                horizontalLineTo(2f)
                close()
                moveTo(22f, 3f)
                horizontalLineTo(16f)
                arcTo(4f, 4f, 0f, false, false, 12f, 7f)
                verticalLineTo(21f)
                arcTo(3f, 3f, 0f, false, true, 15f, 18f)
                horizontalLineTo(22f)
                close()
            }
        }
    }

    val BarChart3: ImageVector by lazy {
        lucideIcon("BarChart3") {
            strokePath {
                moveTo(3f, 3f)
                verticalLineTo(21f)
                horizontalLineTo(21f)
                moveTo(18f, 17f)
                verticalLineTo(9f)
                moveTo(13f, 17f)
                verticalLineTo(5f)
                moveTo(8f, 17f)
                verticalLineTo(14f)
            }
        }
    }

    val FileText: ImageVector by lazy {
        lucideIcon("FileText") {
            strokePath {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f)
                close()
                moveTo(14f, 2f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
                moveTo(16f, 13f)
                horizontalLineTo(8f)
                moveTo(16f, 17f)
                horizontalLineTo(8f)
                moveTo(10f, 9f)
                horizontalLineTo(8f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        lucideIcon("Calendar") {
            strokePath {
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 6f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 20f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, true, 5f, 4f)
                close()
                moveTo(16f, 2f)
                verticalLineTo(6f)
                moveTo(8f, 2f)
                verticalLineTo(6f)
                moveTo(3f, 10f)
                horizontalLineTo(21f)
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        lucideIcon("Bookmark") {
            strokePath {
                moveTo(19f, 21f)
                lineTo(12f, 16f)
                lineTo(5f, 21f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 7f, 3f)
                horizontalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 19f, 5f)
                close()
            }
        }
    }

    val BookmarkCheck: ImageVector by lazy {
        lucideIcon("BookmarkCheck") {
            strokePath {
                moveTo(19f, 21f)
                lineTo(12f, 16f)
                lineTo(5f, 21f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 7f, 3f)
                horizontalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 19f, 5f)
                close()
                moveTo(9f, 10f)
                lineTo(11f, 12f)
                lineTo(15f, 8f)
            }
        }
    }

    val CheckCircle2: ImageVector by lazy {
        lucideIcon("CheckCircle2") {
            strokePath {
                moveTo(22f, 12f)
                arcTo(10f, 10f, 0f, true, true, 2f, 12f)
                arcTo(10f, 10f, 0f, true, true, 22f, 12f)
                close()
                moveTo(9f, 12f)
                lineTo(11f, 14f)
                lineTo(15f, 10f)
            }
        }
    }

    val AlertCircle: ImageVector by lazy {
        lucideIcon("AlertCircle") {
            strokePath {
                moveTo(22f, 12f)
                arcTo(10f, 10f, 0f, true, true, 2f, 12f)
                arcTo(10f, 10f, 0f, true, true, 22f, 12f)
                close()
                moveTo(12f, 8f)
                verticalLineTo(12f)
                moveTo(12f, 16f)
                horizontalLineTo(12.01f)
            }
        }
    }

    val WifiOff: ImageVector by lazy {
        lucideIcon("WifiOff") {
            strokePath {
                moveTo(2f, 2f)
                lineTo(22f, 22f)
                moveTo(8.5f, 16.5f)
                arcTo(5f, 5f, 0f, false, true, 15.5f, 16.5f)
                moveTo(5f, 13f)
                arcTo(10f, 10f, 0f, false, true, 11.4f, 10.2f)
                moveTo(16.7f, 11.1f)
                arcTo(10f, 10f, 0f, false, true, 19f, 13f)
                moveTo(2f, 8.8f)
                arcTo(15f, 15f, 0f, false, true, 6.2f, 6.2f)
                moveTo(10.7f, 5.1f)
                arcTo(15f, 15f, 0f, false, true, 22f, 8.8f)
                moveTo(12f, 20f)
                horizontalLineTo(12.01f)
            }
        }
    }

    val Cloud: ImageVector by lazy {
        lucideIcon("Cloud") {
            strokePath {
                moveTo(17.5f, 19f)
                horizontalLineTo(9f)
                arcTo(7f, 7f, 0f, true, true, 15.71f, 10.2f)
                horizontalLineTo(17.5f)
                arcTo(4.5f, 4.5f, 0f, true, true, 17.5f, 19f)
                close()
            }
        }
    }

    val RefreshCw: ImageVector by lazy {
        lucideIcon("RefreshCw") {
            strokePath {
                moveTo(3f, 12f)
                arcTo(9f, 9f, 0f, false, true, 18.36f, 5.64f)
                lineTo(21f, 8f)
                moveTo(21f, 3f)
                verticalLineTo(8f)
                horizontalLineTo(16f)
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, false, true, 5.64f, 18.36f)
                lineTo(3f, 16f)
                moveTo(3f, 21f)
                verticalLineTo(16f)
                horizontalLineTo(8f)
            }
        }
    }

    val UploadCloud: ImageVector by lazy {
        lucideIcon("UploadCloud") {
            strokePath {
                moveTo(16f, 16f)
                lineTo(12f, 12f)
                lineTo(8f, 16f)
                moveTo(12f, 12f)
                verticalLineTo(21f)
                moveTo(20.39f, 18.39f)
                arcTo(5f, 5f, 0f, false, false, 18f, 9f)
                horizontalLineTo(16.74f)
                arcTo(8f, 8f, 0f, true, false, 4f, 16.3f)
            }
        }
    }

    val Image: ImageVector by lazy {
        lucideIcon("Image") {
            strokePath {
                moveTo(5f, 3f)
                horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 5f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f)
                close()
                moveTo(10.5f, 9f)
                arcTo(1.5f, 1.5f, 0f, true, true, 7.5f, 9f)
                arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 9f)
                close()
                moveTo(21f, 15f)
                lineTo(16f, 10f)
                lineTo(5f, 21f)
            }
        }
    }

    val ZoomIn: ImageVector by lazy {
        lucideIcon("ZoomIn") {
            strokePath {
                moveTo(19f, 11f)
                arcTo(8f, 8f, 0f, true, true, 3f, 11f)
                arcTo(8f, 8f, 0f, true, true, 19f, 11f)
                close()
                moveTo(21f, 21f)
                lineTo(16.65f, 16.65f)
                moveTo(11f, 8f)
                verticalLineTo(14f)
                moveTo(8f, 11f)
                horizontalLineTo(14f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        lucideIcon("Plus") {
            strokePath {
                moveTo(12f, 5f)
                verticalLineTo(19f)
                moveTo(5f, 12f)
                horizontalLineTo(19f)
            }
        }
    }

    val Pencil: ImageVector by lazy {
        lucideIcon("Pencil") {
            strokePath {
                moveTo(17f, 3f)
                arcTo(2.83f, 2.83f, 0f, true, true, 21f, 7f)
                lineTo(7.5f, 20.5f)
                lineTo(2f, 22f)
                lineTo(3.5f, 16.5f)
                close()
            }
        }
    }

    val Trash2: ImageVector by lazy {
        lucideIcon("Trash2") {
            strokePath {
                moveTo(3f, 6f)
                horizontalLineTo(21f)
                moveTo(19f, 6f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 17f, 22f)
                horizontalLineTo(7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 20f)
                verticalLineTo(6f)
                moveTo(8f, 6f)
                verticalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 10f, 2f)
                horizontalLineTo(14f)
                arcTo(2f, 2f, 0f, false, true, 16f, 4f)
                verticalLineTo(6f)
                moveTo(10f, 11f)
                verticalLineTo(17f)
                moveTo(14f, 11f)
                verticalLineTo(17f)
            }
        }
    }

    val FileDown: ImageVector by lazy {
        lucideIcon("FileDown") {
            strokePath {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f)
                close()
                moveTo(14f, 2f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
                moveTo(12f, 18f)
                verticalLineTo(12f)
                moveTo(9f, 15f)
                lineTo(12f, 18f)
                lineTo(15f, 15f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        lucideIcon("ExternalLink") {
            strokePath {
                moveTo(15f, 3f)
                horizontalLineTo(21f)
                verticalLineTo(9f)
                moveTo(10f, 14f)
                lineTo(21f, 3f)
                moveTo(18f, 13f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 16f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(8f)
                arcTo(2f, 2f, 0f, false, true, 5f, 6f)
                horizontalLineTo(11f)
            }
        }
    }

    val Download: ImageVector by lazy {
        lucideIcon("Download") {
            strokePath {
                moveTo(21f, 15f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(15f)
                moveTo(7f, 10f)
                lineTo(12f, 15f)
                lineTo(17f, 10f)
                moveTo(12f, 15f)
                verticalLineTo(3f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        lucideIcon("Clock") {
            strokePath {
                moveTo(22f, 12f)
                arcTo(10f, 10f, 0f, true, true, 2f, 12f)
                arcTo(10f, 10f, 0f, true, true, 22f, 12f)
                close()
                moveTo(12f, 6f)
                verticalLineTo(12f)
                lineTo(16f, 14f)
            }
        }
    }

    val X: ImageVector by lazy {
        lucideIcon("X") {
            strokePath {
                moveTo(18f, 6f)
                lineTo(6f, 18f)
                moveTo(6f, 6f)
                lineTo(18f, 18f)
            }
        }
    }
}
