package com.nonamebelow.bot.platform

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Activity supplies the one-time system consent result; this adapter owns service start/stop. */
class MediaProjectionScreenCapture(context: Context) : ScreenCapture {
    private val appContext = context.applicationContext
    private var permissionResultCode: Int? = null
    private var permissionData: Intent? = null

    fun providePermissionResult(resultCode: Int, data: Intent?) {
        if (data == null) {
            permissionResultCode = null
            permissionData = null
            return
        }
        permissionResultCode = resultCode
        permissionData = Intent(data)
    }

    override suspend fun start(): CaptureStartResult {
        when (CaptureServiceRuntime.state.value) {
            CaptureLifecycleState.CAPTURING -> {
                permissionResultCode = null
                permissionData = null
                return CaptureStartResult.Started
            }
            CaptureLifecycleState.STARTING, CaptureLifecycleState.STOPPING -> {
                permissionResultCode = null
                permissionData = null
                return CaptureStartResult.Failed("Capture is already starting or stopping")
            }
            else -> Unit
        }

        val resultCode = permissionResultCode ?: return CaptureStartResult.PermissionRequired
        val resultData = permissionData ?: return CaptureStartResult.PermissionRequired
        return try {
            CaptureServiceRuntime.updateState(CaptureLifecycleState.STARTING)
            val serviceIntent = Intent(appContext, MediaProjectionCaptureService::class.java)
                .putExtra(MediaProjectionCaptureService.EXTRA_RESULT_CODE, resultCode)
                .putExtra(MediaProjectionCaptureService.EXTRA_RESULT_DATA, resultData)
            ContextCompat.startForegroundService(appContext, serviceIntent)
            // Android 14+ does not allow reusing a MediaProjection consent token.
            permissionResultCode = null
            permissionData = null

            val finalState = withTimeoutOrNull(8_000L) {
                CaptureServiceRuntime.state.first {
                    it == CaptureLifecycleState.CAPTURING || it == CaptureLifecycleState.FAILED
                }
            }
            when (finalState) {
                CaptureLifecycleState.CAPTURING -> CaptureStartResult.Started
                CaptureLifecycleState.FAILED -> CaptureStartResult.Failed(
                    CaptureServiceRuntime.failureReason.value ?: "MediaProjection service failed to start",
                )
                else -> {
                    val reason = "Timed out waiting for screen capture to start"
                    CaptureServiceRuntime.updateFailureReason(reason)
                    CaptureServiceRuntime.updateState(CaptureLifecycleState.FAILED)
                    try {
                        appContext.startService(
                            Intent(appContext, MediaProjectionCaptureService::class.java)
                                .setAction(MediaProjectionCaptureService.ACTION_STOP),
                        )
                    } catch (_: Exception) { }
                    CaptureStartResult.Failed(reason)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            permissionResultCode = null
            permissionData = null
            val reason = error.message ?: error.javaClass.simpleName
            CaptureServiceRuntime.updateFailureReason(reason)
            CaptureServiceRuntime.updateState(CaptureLifecycleState.FAILED)
            CaptureStartResult.Failed(reason)
        }
    }

    override suspend fun stop() {
        if (CaptureServiceRuntime.state.value == CaptureLifecycleState.STOPPED ||
            CaptureServiceRuntime.state.value == CaptureLifecycleState.FAILED
        ) {
            permissionResultCode = null
            permissionData = null
            return
        }
        try {
            appContext.startService(
                Intent(appContext, MediaProjectionCaptureService::class.java)
                    .setAction(MediaProjectionCaptureService.ACTION_STOP),
            )
        } catch (_: Exception) {
            CaptureServiceRuntime.updateState(CaptureLifecycleState.FAILED)
        }
        val finalState = withTimeoutOrNull(3_000L) {
            CaptureServiceRuntime.state.first {
                it == CaptureLifecycleState.STOPPED || it == CaptureLifecycleState.FAILED
            }
        }
        if (finalState == null) {
            CaptureServiceRuntime.updateFailureReason("Timed out waiting for screen capture to stop")
            CaptureServiceRuntime.updateState(CaptureLifecycleState.FAILED)
        }
        permissionResultCode = null
        permissionData = null
    }

    override fun frames(): Flow<ScreenFrame> = CaptureServiceRuntime.frames
}
