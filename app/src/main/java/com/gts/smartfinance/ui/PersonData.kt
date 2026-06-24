package com.gts.smartfinance.ui

import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import com.gts.smartfinance.common.remote.Assignment

class PersonProvider : CollectionPreviewParameterProvider<Assignment>(
    listOf(
        Assignment("ISS", "Chris Cassidy"),
        Assignment("ISS", "Anatoli Ivanishin")
    )
)
