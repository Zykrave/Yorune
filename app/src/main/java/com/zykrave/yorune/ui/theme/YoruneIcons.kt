package com.zykrave.yorune.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Central icon registry backed by Material Outlined icons, with solid variants for
 * [PlaySolid], [PauseSolid], and [FavoriteFilled].
 */
object YoruneIcons {
    val PlaySolid: ImageVector get() = Icons.Filled.PlayArrow
    val PauseSolid: ImageVector get() = Icons.Filled.Pause
    val FavoriteFilled: ImageVector get() = Icons.Filled.Favorite

    val ArrowBack: ImageVector get() = Icons.AutoMirrored.Outlined.ArrowBack
    val KeyboardArrowRight: ImageVector get() = Icons.AutoMirrored.Outlined.KeyboardArrowRight
    val OpenInNew: ImageVector get() = Icons.AutoMirrored.Outlined.OpenInNew
    val PlaylistAdd: ImageVector get() = Icons.AutoMirrored.Outlined.PlaylistAdd
    val QueueMusic: ImageVector get() = Icons.AutoMirrored.Outlined.QueueMusic
    val VolumeDown: ImageVector get() = Icons.AutoMirrored.Outlined.VolumeDown
    val VolumeOff: ImageVector get() = Icons.AutoMirrored.Outlined.VolumeOff
    val VolumeUp: ImageVector get() = Icons.AutoMirrored.Outlined.VolumeUp

    val AccessibilityNew: ImageVector get() = Icons.Outlined.AccessibilityNew
    val Add: ImageVector get() = Icons.Outlined.Add
    val Apps: ImageVector get() = Icons.Outlined.Apps
    val Archive: ImageVector get() = Icons.Outlined.Archive
    val ArrowDownward: ImageVector get() = Icons.Outlined.ArrowDownward
    val ArrowUpward: ImageVector get() = Icons.Outlined.ArrowUpward
    val BarChart: ImageVector get() = Icons.Outlined.BarChart
    val Bedtime: ImageVector get() = Icons.Outlined.Bedtime
    val Bookmark: ImageVector get() = Icons.Outlined.Bookmark
    val BrightnessHigh: ImageVector get() = Icons.Outlined.BrightnessHigh
    val BrightnessLow: ImageVector get() = Icons.Outlined.BrightnessLow
    val BrightnessMedium: ImageVector get() = Icons.Outlined.BrightnessMedium
    val Check: ImageVector get() = Icons.Outlined.Check
    val CheckCircle: ImageVector get() = Icons.Outlined.CheckCircle
    val CleaningServices: ImageVector get() = Icons.Outlined.CleaningServices
    val Close: ImageVector get() = Icons.Outlined.Close
    val ContentCopy: ImageVector get() = Icons.Outlined.ContentCopy
    val CreateNewFolder: ImageVector get() = Icons.Outlined.CreateNewFolder
    val Dashboard: ImageVector get() = Icons.Outlined.Dashboard
    val Delete: ImageVector get() = Icons.Outlined.Delete
    val DriveFileMove: ImageVector get() = Icons.Outlined.DriveFileMove
    val Edit: ImageVector get() = Icons.Outlined.Edit
    val EmojiEvents: ImageVector get() = Icons.Outlined.EmojiEvents
    val Equalizer: ImageVector get() = Icons.Outlined.Equalizer
    val Explore: ImageVector get() = Icons.Outlined.Explore
    val FastForward: ImageVector get() = Icons.Outlined.FastForward
    val FastRewind: ImageVector get() = Icons.Outlined.FastRewind
    val FavoriteBorder: ImageVector get() = Icons.Outlined.FavoriteBorder
    val FileDownload: ImageVector get() = Icons.Outlined.FileDownload
    val Folder: ImageVector get() = Icons.Outlined.Folder
    val FolderOff: ImageVector get() = Icons.Outlined.FolderOff
    val GraphicEq: ImageVector get() = Icons.Outlined.GraphicEq
    val GridView: ImageVector get() = Icons.Outlined.GridView
    val History: ImageVector get() = Icons.Outlined.History
    val Home: ImageVector get() = Icons.Outlined.Home
    val Image: ImageVector get() = Icons.Outlined.Image
    val Info: ImageVector get() = Icons.Outlined.Info
    val InsertDriveFile: ImageVector get() = Icons.Outlined.InsertDriveFile
    val KeyboardArrowDown: ImageVector get() = Icons.Outlined.KeyboardArrowDown
    val Language: ImageVector get() = Icons.Outlined.Language
    val Layers: ImageVector get() = Icons.Outlined.Layers
    val LibraryMusic: ImageVector get() = Icons.Outlined.LibraryMusic
    val Lock: ImageVector get() = Icons.Outlined.Lock
    val Lyrics: ImageVector get() = Icons.Outlined.Lyrics
    val MoreVert: ImageVector get() = Icons.Outlined.MoreVert
    val Movie: ImageVector get() = Icons.Outlined.Movie
    val MusicNote: ImageVector get() = Icons.Outlined.MusicNote
    val MyLocation: ImageVector get() = Icons.Outlined.MyLocation
    val Notifications: ImageVector get() = Icons.Outlined.Notifications
    val NotificationsActive: ImageVector get() = Icons.Outlined.NotificationsActive
    val Palette: ImageVector get() = Icons.Outlined.Palette
    val PlayArrow: ImageVector get() = Icons.Outlined.PlayArrow
    val PlaylistPlay: ImageVector get() = Icons.Outlined.PlaylistPlay
    val PowerSettingsNew: ImageVector get() = Icons.Outlined.PowerSettingsNew
    val QueuePlayNext: ImageVector get() = Icons.Outlined.QueuePlayNext
    val Refresh: ImageVector get() = Icons.Outlined.Refresh
    val Repeat: ImageVector get() = Icons.Outlined.Repeat
    val RepeatOne: ImageVector get() = Icons.Outlined.RepeatOne
    val Restore: ImageVector get() = Icons.Outlined.Restore
    val Save: ImageVector get() = Icons.Outlined.Save
    val Search: ImageVector get() = Icons.Outlined.Search
    val Settings: ImageVector get() = Icons.Outlined.Settings
    val Share: ImageVector get() = Icons.Outlined.Share
    val Shuffle: ImageVector get() = Icons.Outlined.Shuffle
    val SkipNext: ImageVector get() = Icons.Outlined.SkipNext
    val SkipPrevious: ImageVector get() = Icons.Outlined.SkipPrevious
    val Sort: ImageVector get() = Icons.Outlined.Sort
    val Speaker: ImageVector get() = Icons.Outlined.Speaker
    val Speed: ImageVector get() = Icons.Outlined.Speed
    val Storage: ImageVector get() = Icons.Outlined.Storage
    val SystemUpdate: ImageVector get() = Icons.Outlined.SystemUpdate
    val TouchApp: ImageVector get() = Icons.Outlined.TouchApp
    val Tune: ImageVector get() = Icons.Outlined.Tune
    val ViewCarousel: ImageVector get() = Icons.Outlined.ViewCarousel
    val ViewList: ImageVector get() = Icons.Outlined.ViewList

    val Telegram: ImageVector by lazy {
        ImageVector.Builder(
            name = "Telegram",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21.4f, 3.6f)
                lineTo(2.4f, 11.0f)
                curveTo(1.8f, 11.2f, 1.8f, 12.0f, 2.4f, 12.2f)
                lineTo(7.4f, 13.9f)
                lineTo(18.0f, 7.3f)
                lineTo(10.0f, 15.1f)
                lineTo(10.0f, 19.6f)
                curveTo(10.0f, 20.2f, 10.7f, 20.5f, 11.1f, 20.0f)
                lineTo(13.8f, 17.1f)
                lineTo(18.0f, 20.2f)
                curveTo(18.5f, 20.6f, 19.2f, 20.3f, 19.4f, 19.7f)
                lineTo(22.2f, 4.5f)
                curveTo(22.3f, 3.8f, 21.9f, 3.4f, 21.4f, 3.6f)
                close()
            }
        }.build()
    }

    val GitHub: ImageVector by lazy {
        ImageVector.Builder(
            name = "GitHub",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.0f, 2.0f)
                curveTo(6.477f, 2.0f, 2.0f, 6.484f, 2.0f, 12.017f)
                curveToRelative(0.0f, 4.425f, 2.865f, 8.18f, 6.839f, 9.504f)
                curveToRelative(0.5f, 0.092f, 0.682f, -0.217f, 0.682f, -0.483f)
                curveToRelative(0.0f, -0.237f, -0.008f, -0.868f, -0.013f, -1.703f)
                curveToRelative(-2.782f, 0.605f, -3.369f, -1.343f, -3.369f, -1.343f)
                curveToRelative(-0.454f, -1.158f, -1.11f, -1.466f, -1.11f, -1.466f)
                curveToRelative(-0.908f, -0.62f, 0.069f, -0.608f, 0.069f, -0.608f)
                curveToRelative(1.003f, 0.07f, 1.531f, 1.032f, 1.531f, 1.032f)
                curveToRelative(0.892f, 1.53f, 2.341f, 1.088f, 2.91f, 0.832f)
                curveToRelative(0.092f, -0.647f, 0.35f, -1.088f, 0.636f, -1.338f)
                curveToRelative(-2.22f, -0.253f, -4.555f, -1.113f, -4.555f, -4.951f)
                curveToRelative(0.0f, -1.093f, 0.39f, -1.988f, 1.029f, -2.688f)
                curveToRelative(-0.103f, -0.253f, -0.446f, -1.272f, 0.098f, -2.65f)
                curveToRelative(0.0f, 0.0f, 0.84f, -0.27f, 2.75f, 1.026f)
                curveToRelative(0.798f, -0.222f, 1.654f, -0.333f, 2.504f, -0.337f)
                curveToRelative(0.85f, 0.004f, 1.705f, 0.115f, 2.504f, 0.337f)
                curveToRelative(1.909f, -1.296f, 2.747f, -1.027f, 2.747f, -1.027f)
                curveToRelative(0.546f, 1.379f, 0.202f, 2.398f, 0.1f, 2.651f)
                curveToRelative(0.64f, 0.7f, 1.028f, 1.595f, 1.028f, 2.688f)
                curveToRelative(0.0f, 3.848f, -2.339f, 4.695f, -4.566f, 4.943f)
                curveToRelative(0.359f, 0.309f, 0.678f, 0.92f, 0.678f, 1.855f)
                curveToRelative(0.0f, 1.338f, -0.012f, 2.419f, -0.012f, 2.747f)
                curveToRelative(0.0f, 0.268f, 0.18f, 0.58f, 0.688f, 0.482f)
                curveTo(19.138f, 20.193f, 22.0f, 16.439f, 22.0f, 12.017f)
                curveTo(22.0f, 6.484f, 17.522f, 2.0f, 12.0f, 2.0f)
                close()
            }
        }.build()
    }

    val YouTube: ImageVector by lazy {
        ImageVector.Builder(
            name = "YouTube",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd
            ) {
                moveTo(21.58f, 7.19f)
                curveTo(21.35f, 6.33f, 20.67f, 5.65f, 19.81f, 5.42f)
                curveTo(18.25f, 5.0f, 12.0f, 5.0f, 12.0f, 5.0f)
                curveTo(12.0f, 5.0f, 5.75f, 5.0f, 4.19f, 5.42f)
                curveTo(3.33f, 5.65f, 2.65f, 6.33f, 2.42f, 7.19f)
                curveTo(2.0f, 8.75f, 2.0f, 12.0f, 2.0f, 12.0f)
                curveTo(2.0f, 12.0f, 2.0f, 15.25f, 2.42f, 16.81f)
                curveTo(2.65f, 17.67f, 3.33f, 18.35f, 4.19f, 18.58f)
                curveTo(5.75f, 19.0f, 12.0f, 19.0f, 12.0f, 19.0f)
                curveTo(12.0f, 19.0f, 18.25f, 19.0f, 19.81f, 18.58f)
                curveTo(20.67f, 18.35f, 21.35f, 17.67f, 21.58f, 16.81f)
                curveTo(22.0f, 15.25f, 22.0f, 12.0f, 22.0f, 12.0f)
                curveTo(22.0f, 12.0f, 22.0f, 8.75f, 21.58f, 7.19f)
                close()
                moveTo(10.0f, 15.0f)
                lineTo(10.0f, 9.0f)
                lineTo(15.2f, 12.0f)
                close()
            }
        }.build()
    }
}
