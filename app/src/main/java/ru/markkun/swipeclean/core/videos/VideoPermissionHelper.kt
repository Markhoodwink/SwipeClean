package ru.markkun.swipeclean.core.videos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import ru.markkun.swipeclean.core.permissions.MediaPermissionState

/**
 * Определяет статус разрешений на доступ к видеофайлам на разных версиях Android.
 */
object VideoPermissionHelper {

    fun checkState(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): MediaPermissionState {
        return resolvePermissionState(sdkInt) { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("InlinedApi")
    fun resolvePermissionState(
        sdkInt: Int,
        isGranted: (String) -> Boolean,
    ): MediaPermissionState {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                when {
                    isGranted(Manifest.permission.READ_MEDIA_VIDEO) -> MediaPermissionState.FULL_ACCESS
                    isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> MediaPermissionState.PARTIAL_ACCESS
                    else -> MediaPermissionState.DENIED
                }
            }
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> {
                if (isGranted(Manifest.permission.READ_MEDIA_VIDEO)) {
                    MediaPermissionState.FULL_ACCESS
                } else {
                    MediaPermissionState.DENIED
                }
            }
            else -> {
                if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    MediaPermissionState.FULL_ACCESS
                } else {
                    MediaPermissionState.DENIED
                }
            }
        }
    }

    @SuppressLint("InlinedApi")
    fun permissionsToRequest(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
        return when {
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }
    }

    @SuppressLint("InlinedApi")
    fun fullAccessPermissionsToRequest(sdkInt: Int = Build.VERSION.SDK_INT): Array<String> {
        return when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }
    }
}
