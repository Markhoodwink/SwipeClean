package ru.markkun.swipeclean.core.permissions

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPermissionHelperTest {

    @Test
    fun `api 30 resolves full access when READ_EXTERNAL_STORAGE is granted`() {
        val state = MediaPermissionHelper.resolvePermissionState(sdkInt = 30) { permission ->
            permission == Manifest.permission.READ_EXTERNAL_STORAGE
        }

        assertEquals(MediaPermissionState.FULL_ACCESS, state)
    }

    @Test
    fun `api 30 resolves denied when READ_EXTERNAL_STORAGE is denied`() {
        val state = MediaPermissionHelper.resolvePermissionState(sdkInt = 30) { false }

        assertEquals(MediaPermissionState.DENIED, state)
    }

    @Test
    fun `api 33 resolves full access when READ_MEDIA_IMAGES is granted`() {
        val state = MediaPermissionHelper.resolvePermissionState(sdkInt = 33) { permission ->
            permission == Manifest.permission.READ_MEDIA_IMAGES
        }

        assertEquals(MediaPermissionState.FULL_ACCESS, state)
    }

    @Test
    fun `api 33 resolves denied when READ_MEDIA_IMAGES is denied`() {
        val state = MediaPermissionHelper.resolvePermissionState(sdkInt = 33) { permission ->
            permission == Manifest.permission.READ_EXTERNAL_STORAGE
        }

        assertEquals(MediaPermissionState.DENIED, state)
    }

    @Test
    fun `api 34 and 35 resolve full access when READ_MEDIA_IMAGES is granted`() {
        listOf(34, 35).forEach { api ->
            val state = MediaPermissionHelper.resolvePermissionState(sdkInt = api) { permission ->
                permission == Manifest.permission.READ_MEDIA_IMAGES ||
                    permission == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
            assertEquals(MediaPermissionState.FULL_ACCESS, state)
        }
    }

    @Test
    fun `api 34 and 35 resolve partial access when only VISUAL_USER_SELECTED is granted`() {
        listOf(34, 35).forEach { api ->
            val state = MediaPermissionHelper.resolvePermissionState(sdkInt = api) { permission ->
                permission == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
            assertEquals(MediaPermissionState.PARTIAL_ACCESS, state)
        }
    }

    @Test
    fun `api 34 and 35 resolve denied when neither image permission is granted`() {
        listOf(34, 35).forEach { api ->
            val state = MediaPermissionHelper.resolvePermissionState(sdkInt = api) { false }
            assertEquals(MediaPermissionState.DENIED, state)
        }
    }

    @Test
    fun `permissionsToRequest returns expected permissions per API level`() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            MediaPermissionHelper.permissionsToRequest(sdkInt = 30),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES),
            MediaPermissionHelper.permissionsToRequest(sdkInt = 33),
        )
        assertArrayEquals(
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            MediaPermissionHelper.permissionsToRequest(sdkInt = 34),
        )
    }
}
