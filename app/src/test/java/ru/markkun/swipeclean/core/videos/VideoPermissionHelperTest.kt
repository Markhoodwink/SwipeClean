package ru.markkun.swipeclean.core.videos

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.markkun.swipeclean.core.permissions.MediaPermissionState

class VideoPermissionHelperTest {

    @Test
    fun `api 30 resolves full access when READ_EXTERNAL_STORAGE is granted`() {
        val state = VideoPermissionHelper.resolvePermissionState(sdkInt = 30) { permission ->
            permission == Manifest.permission.READ_EXTERNAL_STORAGE
        }

        assertEquals(MediaPermissionState.FULL_ACCESS, state)
    }

    @Test
    fun `api 30 resolves denied when READ_EXTERNAL_STORAGE is denied`() {
        val state = VideoPermissionHelper.resolvePermissionState(sdkInt = 30) { false }

        assertEquals(MediaPermissionState.DENIED, state)
    }

    @Test
    fun `api 33 resolves full access when READ_MEDIA_VIDEO is granted`() {
        val state = VideoPermissionHelper.resolvePermissionState(sdkInt = 33) { permission ->
            permission == Manifest.permission.READ_MEDIA_VIDEO
        }

        assertEquals(MediaPermissionState.FULL_ACCESS, state)
    }

    @Test
    fun `api 33 resolves denied when READ_MEDIA_VIDEO is denied`() {
        val state = VideoPermissionHelper.resolvePermissionState(sdkInt = 33) { permission ->
            permission == Manifest.permission.READ_EXTERNAL_STORAGE
        }

        assertEquals(MediaPermissionState.DENIED, state)
    }

    @Test
    fun `api 34 and 35 resolve full access when READ_MEDIA_VIDEO is granted`() {
        listOf(34, 35).forEach { api ->
            val state = VideoPermissionHelper.resolvePermissionState(sdkInt = api) { permission ->
                permission == Manifest.permission.READ_MEDIA_VIDEO ||
                    permission == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
            assertEquals(MediaPermissionState.FULL_ACCESS, state)
        }
    }

    @Test
    fun `api 34 and 35 resolve partial access when only VISUAL_USER_SELECTED is granted`() {
        listOf(34, 35).forEach { api ->
            val state = VideoPermissionHelper.resolvePermissionState(sdkInt = api) { permission ->
                permission == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
            assertEquals(MediaPermissionState.PARTIAL_ACCESS, state)
        }
    }

    @Test
    fun `api 34 and 35 resolve denied when neither video permission is granted`() {
        listOf(34, 35).forEach { api ->
            val state = VideoPermissionHelper.resolvePermissionState(sdkInt = api) { false }
            assertEquals(MediaPermissionState.DENIED, state)
        }
    }

    @Test
    fun `permissionsToRequest returns expected permissions per API level`() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            VideoPermissionHelper.permissionsToRequest(sdkInt = 30),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            VideoPermissionHelper.permissionsToRequest(sdkInt = 33),
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            VideoPermissionHelper.permissionsToRequest(sdkInt = 34),
        )
    }

    @Test
    fun `fullAccessPermissionsToRequest returns expected permissions per API level`() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            VideoPermissionHelper.fullAccessPermissionsToRequest(sdkInt = 30),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            VideoPermissionHelper.fullAccessPermissionsToRequest(sdkInt = 33),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            VideoPermissionHelper.fullAccessPermissionsToRequest(sdkInt = 34),
        )
    }
}
