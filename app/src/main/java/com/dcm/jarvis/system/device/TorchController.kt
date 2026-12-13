package com.dcm.jarvis.system.device

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** Control real de la linterna mediante CameraManager (sin cámara abierta). */
class TorchController(private val context: Context) {

    private var cameraId: String? = null
    var isOn: Boolean = false
        private set

    private fun cameraWithFlash(): String? {
        cameraId?.let { return it }
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        val id = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false) &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
        cameraId = id
        return id
    }

    fun available(): Boolean = cameraWithFlash() != null

    fun set(on: Boolean): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val id = cameraWithFlash() ?: return false
        return runCatching {
            manager.setTorchMode(id, on)
            isOn = on
            true
        }.getOrDefault(false)
    }

    fun toggle(): Boolean = set(!isOn)
}
