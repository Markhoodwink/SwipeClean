package ru.markkun.swipeclean.core.ml

import android.net.Uri

interface MediaMlAnalyzer : AutoCloseable {
    suspend fun analyze(uri: Uri): MlAnalysisResult?
}
