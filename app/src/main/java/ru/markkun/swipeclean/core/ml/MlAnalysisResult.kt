package ru.markkun.swipeclean.core.ml

data class MlImageLabel(
    val text: String,
    val confidence: Float,
)

data class MlAnalysisResult(
    val hasFace: Boolean,
    val textCharCount: Int,
    val textBlockCount: Int,
    val labels: List<MlImageLabel>,
    val isDocumentLike: Boolean,
    val recognizedText: String = "",
)
