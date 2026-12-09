package com.rasid.balances.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Cohesive Lucide-style stroke icon system (24dp viewport, 1.9px rounded strokes)
 * so all screens, sheets, buttons, and navigation share one uniform visual language.
 */
object AppIcons {

    private inline fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
    }

    private fun ImageVector.Builder.strokePath(block: PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    val Users: ImageVector by lazy {
        strokeIcon("Users") {
            strokePath {
                moveTo(16f, 21f); verticalLineToRelative(-2f); arcTo(4f, 4f, 0f, false, false, 12f, 15f)
                horizontalLineTo(6f); arcTo(4f, 4f, 0f, false, false, 2f, 19f); verticalLineToRelative(2f)
                moveTo(9f, 11f); arcTo(4f, 4f, 0f, true, false, 9f, 3f); arcTo(4f, 4f, 0f, true, false, 9f, 11f)
                moveTo(22f, 21f); verticalLineToRelative(-2f); arcTo(4f, 4f, 0f, false, false, 19f, 15.13f)
                moveTo(16f, 3.13f); arcTo(4f, 4f, 0f, false, true, 16f, 10.88f)
            }
        }
    }

    val FileSpreadsheet: ImageVector by lazy {
        strokeIcon("FileSpreadsheet") {
            strokePath {
                moveTo(14f, 2f); horizontalLineTo(6f); arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f); arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f); close()
                moveTo(14f, 2f); verticalLineTo(8f); horizontalLineTo(20f)
                moveTo(8f, 13f); horizontalLineTo(16f)
                moveTo(8f, 17f); horizontalLineTo(16f)
                moveTo(12f, 11f); verticalLineTo(19f)
            }
        }
    }

    val MessageCircle: ImageVector by lazy {
        strokeIcon("MessageCircle") {
            strokePath {
                moveTo(21f, 11.5f); arcTo(8.38f, 8.38f, 0f, false, true, 20.1f, 15.3f)
                arcTo(8.5f, 8.5f, 0f, false, true, 12.5f, 20f); arcTo(8.38f, 8.38f, 0f, false, true, 8.7f, 19.1f)
                lineTo(3f, 21f); lineTo(4.9f, 15.3f); arcTo(8.38f, 8.38f, 0f, false, true, 4f, 11.5f)
                arcTo(8.5f, 8.5f, 0f, false, true, 8.7f, 3.9f); arcTo(8.38f, 8.38f, 0f, false, true, 12.5f, 3f)
                horizontalLineTo(13f); arcTo(8.48f, 8.48f, 0f, false, true, 21f, 11f); close()
            }
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        strokeIcon("SlidersHorizontal") {
            strokePath {
                moveTo(21f, 4f); horizontalLineTo(14f); moveTo(10f, 4f); horizontalLineTo(3f)
                moveTo(21f, 12f); horizontalLineTo(12f); moveTo(8f, 12f); horizontalLineTo(3f)
                moveTo(21f, 20f); horizontalLineTo(16f); moveTo(12f, 20f); horizontalLineTo(3f)
                moveTo(14f, 2f); verticalLineTo(6f)
                moveTo(8f, 10f); verticalLineTo(14f)
                moveTo(16f, 18f); verticalLineTo(22f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            strokePath {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            strokePath {
                moveTo(11f, 19f); arcTo(8f, 8f, 0f, true, false, 11f, 3f); arcTo(8f, 8f, 0f, true, false, 11f, 19f)
                moveTo(21f, 21f); lineTo(16.65f, 16.65f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            strokePath {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            strokePath {
                moveTo(20f, 6f); lineTo(9f, 17f); lineTo(4f, 12f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            strokePath {
                moveTo(22f, 11.08f); verticalLineToRelative(0.92f)
                arcTo(10f, 10f, 0f, true, true, 16.07f, 2.86f)
                moveTo(22f, 4f); lineTo(12f, 14.01f); lineTo(9f, 11.01f)
            }
        }
    }

    val AlertTriangle: ImageVector by lazy {
        strokeIcon("AlertTriangle") {
            strokePath {
                moveTo(10.29f, 3.86f); lineTo(1.82f, 18f); arcTo(2f, 2f, 0f, false, false, 3.53f, 21f)
                horizontalLineTo(20.47f); arcTo(2f, 2f, 0f, false, false, 22.18f, 18f)
                lineTo(13.71f, 3.86f); arcTo(2f, 2f, 0f, false, false, 10.29f, 3.86f); close()
                moveTo(12f, 9f); verticalLineTo(13f)
                moveTo(12f, 17f); horizontalLineToRelative(0.01f)
            }
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info") {
            strokePath {
                moveTo(12f, 22f); arcTo(10f, 10f, 0f, true, false, 12f, 2f); arcTo(10f, 10f, 0f, true, false, 12f, 22f)
                moveTo(12f, 16f); verticalLineTo(12f)
                moveTo(12f, 8f); horizontalLineToRelative(0.01f)
            }
        }
    }

    val Phone: ImageVector by lazy {
        strokeIcon("Phone") {
            strokePath {
                moveTo(22f, 16.92f); verticalLineToRelative(3f); arcTo(2f, 2f, 0f, false, true, 19.82f, 22f)
                arcTo(19.79f, 19.79f, 0f, false, true, 11.19f, 18.93f)
                arcTo(19.5f, 19.5f, 0f, false, true, 5.19f, 12.93f)
                arcTo(19.79f, 19.79f, 0f, false, true, 2.12f, 4.25f)
                arcTo(2f, 2f, 0f, false, true, 4.11f, 2f); horizontalLineToRelative(3f)
                arcTo(2f, 2f, 0f, false, true, 9.11f, 3.72f)
                lineTo(9.81f, 6.53f); arcTo(2f, 2f, 0f, false, true, 9.35f, 8.64f)
                lineTo(8.09f, 9.91f); arcTo(16f, 16f, 0f, false, false, 14.09f, 15.91f)
                lineTo(15.36f, 14.65f); arcTo(2f, 2f, 0f, false, true, 17.47f, 14.19f)
                lineTo(20.28f, 14.89f); arcTo(2f, 2f, 0f, false, true, 22f, 16.92f); close()
            }
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            strokePath {
                moveTo(22f, 2f); lineTo(11f, 13f)
                moveTo(22f, 2f); lineTo(15f, 22f); lineTo(11f, 13f); lineTo(2f, 9f); close()
            }
        }
    }

    val ArrowUpDown: ImageVector by lazy {
        strokeIcon("ArrowUpDown") {
            strokePath {
                moveTo(21f, 16f); lineTo(17f, 20f); lineTo(13f, 16f)
                moveTo(17f, 20f); verticalLineTo(4f)
                moveTo(3f, 8f); lineTo(7f, 4f); lineTo(11f, 8f)
                moveTo(7f, 4f); verticalLineTo(20f)
            }
        }
    }

    val MoreVertical: ImageVector by lazy {
        strokeIcon("MoreVertical") {
            strokePath {
                moveTo(12f, 13f); arcTo(1f, 1f, 0f, true, false, 12f, 11f); arcTo(1f, 1f, 0f, true, false, 12f, 13f)
                moveTo(12f, 6f); arcTo(1f, 1f, 0f, true, false, 12f, 4f); arcTo(1f, 1f, 0f, true, false, 12f, 6f)
                moveTo(12f, 20f); arcTo(1f, 1f, 0f, true, false, 12f, 18f); arcTo(1f, 1f, 0f, true, false, 12f, 20f)
            }
        }
    }

    val Wallet: ImageVector by lazy {
        strokeIcon("Wallet") {
            strokePath {
                moveTo(19f, 7f); verticalLineTo(4f); arcTo(1f, 1f, 0f, false, false, 18f, 3f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, false, 3f, 5f)
                verticalLineTo(19f); arcTo(2f, 2f, 0f, false, false, 5f, 21f)
                horizontalLineTo(19f); arcTo(2f, 2f, 0f, false, false, 21f, 19f)
                verticalLineTo(9f); arcTo(2f, 2f, 0f, false, false, 19f, 7f); horizontalLineTo(5f)
                moveTo(16f, 14f); horizontalLineToRelative(0.01f)
            }
        }
    }

    val FileText: ImageVector by lazy {
        strokeIcon("FileText") {
            strokePath {
                moveTo(14f, 2f); horizontalLineTo(6f); arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f); arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(8f); close()
                moveTo(14f, 2f); verticalLineTo(8f); horizontalLineTo(20f)
                moveTo(8f, 13f); horizontalLineTo(16f)
                moveTo(8f, 17f); horizontalLineTo(14f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            strokePath {
                moveTo(17f, 3f); arcTo(2.83f, 2.83f, 0f, true, true, 21f, 7f)
                lineTo(7.5f, 20.5f); lineTo(2f, 22f); lineTo(3.5f, 16.5f); close()
            }
        }
    }

    val Archive: ImageVector by lazy {
        strokeIcon("Archive") {
            strokePath {
                moveTo(21f, 8f); verticalLineTo(20f); arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 20f); verticalLineTo(8f)
                moveTo(2f, 3f); horizontalLineTo(22f); verticalLineTo(8f); horizontalLineTo(2f); close()
                moveTo(10f, 13f); horizontalLineTo(14f)
            }
        }
    }

    val ArchiveRestore: ImageVector by lazy {
        strokeIcon("ArchiveRestore") {
            strokePath {
                moveTo(21f, 8f); verticalLineTo(20f); arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 20f); verticalLineTo(8f)
                moveTo(2f, 3f); horizontalLineTo(22f); verticalLineTo(8f); horizontalLineTo(2f); close()
                moveTo(12f, 18f); verticalLineTo(12f)
                moveTo(9f, 15f); lineTo(12f, 12f); lineTo(15f, 15f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            strokePath {
                moveTo(3f, 6f); horizontalLineTo(21f)
                moveTo(19f, 6f); verticalLineTo(20f); arcTo(2f, 2f, 0f, false, true, 17f, 22f)
                horizontalLineTo(7f); arcTo(2f, 2f, 0f, false, true, 5f, 20f); verticalLineTo(6f)
                moveTo(8f, 6f); verticalLineTo(4f); arcTo(2f, 2f, 0f, false, true, 10f, 2f)
                horizontalLineTo(14f); arcTo(2f, 2f, 0f, false, true, 16f, 4f); verticalLineTo(6f)
            }
        }
    }

    val Contacts: ImageVector by lazy {
        strokeIcon("Contacts") {
            strokePath {
                moveTo(4f, 4f); horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                verticalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 18f, 20f); horizontalLineTo(4f); close()
                moveTo(12f, 11f); arcTo(2f, 2f, 0f, true, false, 12f, 7f); arcTo(2f, 2f, 0f, true, false, 12f, 11f)
                moveTo(8f, 16f); arcTo(4f, 4f, 0f, false, true, 16f, 16f)
                moveTo(22f, 8f); horizontalLineTo(20f); moveTo(22f, 12f); horizontalLineTo(20f); moveTo(22f, 16f); horizontalLineTo(20f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("Upload") {
            strokePath {
                moveTo(21f, 15f); verticalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 19f); verticalLineTo(15f)
                moveTo(17f, 8f); lineTo(12f, 3f); lineTo(7f, 8f)
                moveTo(12f, 3f); verticalLineTo(15f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            strokePath {
                moveTo(21f, 15f); verticalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 19f); verticalLineTo(15f)
                moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f)
                moveTo(12f, 15f); verticalLineTo(3f)
            }
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            strokePath {
                moveTo(3f, 12f); arcTo(9f, 9f, 0f, true, false, 5.64f, 5.64f)
                lineTo(3f, 8f); verticalLineTo(3f); lineTo(5.64f, 5.64f)
                moveTo(12f, 7f); verticalLineTo(12f); lineTo(16f, 14f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        strokeIcon("Undo") {
            strokePath {
                moveTo(3f, 7f); verticalLineTo(13f); horizontalLineTo(9f)
                moveTo(3f, 13f); lineTo(7f, 9f); arcTo(8f, 8f, 0f, false, true, 21f, 14f)
            }
        }
    }

    val Columns: ImageVector by lazy {
        strokeIcon("Columns") {
            strokePath {
                moveTo(3f, 5f); horizontalLineTo(21f); verticalLineTo(19f); horizontalLineTo(3f); close()
                moveTo(9f, 5f); verticalLineTo(19f)
                moveTo(15f, 5f); verticalLineTo(19f)
            }
        }
    }

    val TrendingUp: ImageVector by lazy {
        strokeIcon("TrendingUp") {
            strokePath {
                moveTo(22f, 7f); lineTo(13.5f, 15.5f); lineTo(8.5f, 10.5f); lineTo(2f, 17f)
                moveTo(16f, 7f); horizontalLineTo(22f); verticalLineTo(13f)
            }
        }
    }

    val ShieldCheck: ImageVector by lazy {
        strokeIcon("ShieldCheck") {
            strokePath {
                moveTo(12f, 22f); curveTo(12f, 22f, 20f, 18f, 20f, 12f)
                verticalLineTo(5f); lineTo(12f, 2f); lineTo(4f, 5f); verticalLineTo(12f)
                curveTo(4f, 18f, 12f, 22f, 12f, 22f); close()
                moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15f, 10f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            strokePath {
                moveTo(5f, 11f); horizontalLineTo(19f); verticalLineTo(21f); horizontalLineTo(5f); close()
                moveTo(7f, 11f); verticalLineTo(7f); arcTo(5f, 5f, 0f, false, true, 17f, 7f); verticalLineTo(11f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        strokeIcon("Swap") {
            strokePath {
                moveTo(16f, 3f); lineTo(20f, 7f); lineTo(16f, 11f)
                moveTo(20f, 7f); horizontalLineTo(4f)
                moveTo(8f, 21f); lineTo(4f, 17f); lineTo(8f, 13f)
                moveTo(4f, 17f); horizontalLineTo(20f)
            }
        }
    }

    val FlaskTest: ImageVector by lazy {
        strokeIcon("FlaskTest") {
            strokePath {
                moveTo(9f, 3f); horizontalLineTo(15f)
                moveTo(10f, 3f); verticalLineTo(9f); lineTo(5f, 18f); arcTo(2f, 2f, 0f, false, false, 6.72f, 21f)
                horizontalLineTo(17.28f); arcTo(2f, 2f, 0f, false, false, 19f, 18f); lineTo(14f, 9f); verticalLineTo(3f)
                moveTo(7.5f, 14f); horizontalLineTo(16.5f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            strokePath {
                moveTo(2f, 12f); curveTo(4.5f, 7f, 8f, 5f, 12f, 5f); curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
                curveTo(19.5f, 17f, 16f, 19f, 12f, 19f); curveTo(8f, 19f, 4.5f, 17f, 2f, 12f); close()
                moveTo(12f, 15f); arcTo(3f, 3f, 0f, true, false, 12f, 9f); arcTo(3f, 3f, 0f, true, false, 12f, 15f)
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            strokePath {
                moveTo(17.94f, 17.94f); arcTo(10.07f, 10.07f, 0f, false, true, 12f, 19f)
                curveTo(8f, 19f, 4.5f, 17f, 2f, 12f); curveTo(3.2f, 9.6f, 4.9f, 7.8f, 6.9f, 6.6f)
                moveTo(9.9f, 5.2f); arcTo(9.12f, 9.12f, 0f, false, true, 12f, 5f)
                curveTo(16f, 5f, 19.5f, 7f, 22f, 12f); curveTo(21.3f, 13.4f, 20.4f, 14.6f, 19.4f, 15.6f)
                moveTo(14.12f, 14.12f); arcTo(3f, 3f, 0f, true, true, 9.88f, 9.88f)
                moveTo(2f, 2f); lineTo(22f, 22f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            strokePath {
                moveTo(18f, 8f); arcTo(6f, 6f, 0f, false, false, 6f, 8f)
                curveTo(6f, 15f, 3f, 17f, 3f, 17f); horizontalLineTo(21f); curveTo(21f, 17f, 18f, 15f, 18f, 8f)
                moveTo(13.73f, 21f); arcTo(2f, 2f, 0f, false, true, 10.27f, 21f)
            }
        }
    }

    val PieChart: ImageVector by lazy {
        strokeIcon("PieChart") {
            strokePath {
                moveTo(21.21f, 15.89f); arcTo(10f, 10f, 0f, true, true, 8f, 2.83f)
                moveTo(22f, 12f); arcTo(10f, 10f, 0f, false, false, 12f, 2f); verticalLineTo(12f); close()
            }
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        strokeIcon("ArrowUpRight") {
            strokePath {
                moveTo(7f, 17f); lineTo(17f, 7f)
                moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(17f)
            }
        }
    }

    val ArrowDownLeft: ImageVector by lazy {
        strokeIcon("ArrowDownLeft") {
            strokePath {
                moveTo(17f, 7f); lineTo(7f, 17f)
                moveTo(17f, 17f); horizontalLineTo(7f); verticalLineTo(7f)
            }
        }
    }

    val Home: ImageVector by lazy {
        strokeIcon("Home") {
            strokePath {
                moveTo(3f, 9f); lineTo(12f, 2f); lineTo(21f, 9f)
                verticalLineTo(20f); arcTo(2f, 2f, 0f, false, true, 19f, 22f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 20f); close()
                moveTo(9f, 22f); verticalLineTo(12f); horizontalLineTo(15f); verticalLineTo(22f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft") {
            strokePath {
                moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    val Sms: ImageVector by lazy {
        strokeIcon("Sms") {
            strokePath {
                moveTo(21f, 15f); arcTo(2f, 2f, 0f, false, true, 19f, 17f)
                horizontalLineTo(7f); lineTo(3f, 21f); verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f); horizontalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 21f, 5f); close()
                moveTo(8f, 9f); horizontalLineTo(16f)
                moveTo(8f, 13f); horizontalLineTo(13f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        strokeIcon("ChevronUp") {
            strokePath {
                moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f)
            }
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("Share") {
            strokePath {
                moveTo(4f, 12f); verticalLineTo(20f); arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, false, 20f, 20f); verticalLineTo(12f)
                moveTo(16f, 6f); lineTo(12f, 2f); lineTo(8f, 6f)
                moveTo(12f, 2f); verticalLineTo(15f)
            }
        }
    }

    val SimCard: ImageVector by lazy {
        strokeIcon("SimCard") {
            strokePath {
                moveTo(7f, 2f); horizontalLineTo(15f); lineTo(19f, 6f); verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, true, 17f, 22f); horizontalLineTo(7f)
                arcTo(2f, 2f, 0f, false, true, 5f, 20f); verticalLineTo(4f)
                arcTo(2f, 2f, 0f, false, true, 7f, 2f); close()
                moveTo(9f, 11f); horizontalLineTo(15f); verticalLineTo(17f); horizontalLineTo(9f); close()
            }
        }
    }

    val CheckSquare: ImageVector by lazy {
        strokeIcon("CheckSquare") {
            strokePath {
                moveTo(9f, 11f); lineTo(12f, 14f); lineTo(22f, 4f)
                moveTo(21f, 12f); verticalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 19f); verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f); horizontalLineTo(16f)
            }
        }
    }
}
