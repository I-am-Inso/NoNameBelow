package com.nonamebelow.bot.platform

import kotlinx.coroutines.flow.Flow

interface ScreenCapture {
    suspend fun start(): CaptureStartResult
    suspend fun stop()
    fun frames(): Flow<ScreenFrame>
}

