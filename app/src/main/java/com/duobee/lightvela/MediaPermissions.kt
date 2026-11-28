package com.duobee.lightvela

/** 网页 getUserMedia 资源（WebView PermissionRequest.RESOURCE_*）到安卓运行时权限的映射。 */
object MediaPermissions {
    const val AUDIO_CAPTURE = "android.webkit.resource.AUDIO_CAPTURE"
    const val VIDEO_CAPTURE = "android.webkit.resource.VIDEO_CAPTURE"
    const val RECORD_AUDIO = "android.permission.RECORD_AUDIO"
    const val CAMERA = "android.permission.CAMERA"

    /** 只处理麦克风/摄像头；其他资源（如 MIDI、受保护媒体 ID）不在映射里，一律不授予。 */
    fun androidPermissionsFor(resources: Array<String>): Map<String, String> =
        resources.mapNotNull { r ->
            when (r) {
                AUDIO_CAPTURE -> r to RECORD_AUDIO
                VIDEO_CAPTURE -> r to CAMERA
                else -> null
            }
        }.toMap()

    /** 根据已获得的安卓权限算出可授予网页的资源。 */
    fun grantable(resources: Array<String>, hasPermission: (String) -> Boolean): Array<String> =
        androidPermissionsFor(resources).filterValues(hasPermission).keys.toTypedArray()
}
