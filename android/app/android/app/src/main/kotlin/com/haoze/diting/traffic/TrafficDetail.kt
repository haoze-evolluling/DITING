package com.haoze.diting.traffic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeKeyValueRow
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.float
import com.haoze.diting.rootpages.str

@Composable
internal fun RowDetailSheet(
    row: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = (chrome.bottomInset + 16f).dp),
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
                padding = PaddingValues(vertical = 6.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val rows = buildList {
                        add((strings["trafficPackageName"] ?: "") to row.str("detailPackage"))
                        if (row.str("detailAppName").isNotEmpty()) {
                            add((strings["trafficAppName"] ?: "") to row.str("detailAppName"))
                        }
                        add((strings["trafficDown"] ?: "") to row.str("detailDown"))
                        add((strings["trafficUp"] ?: "") to row.str("detailUp"))
                        add((strings["trafficTotal"] ?: "") to row.str("detailTotal"))
                        add((strings["trafficShare"] ?: "") to row.str("detailShare"))
                        add((strings["trafficStartDate"] ?: "") to row.str("detailStartDate"))
                        if (row.bool("hasUpdatedAt")) {
                            add((strings["trafficLastUpdate"] ?: "") to row.str("detailUpdatedAt"))
                        }
                    }
                    for ((label, value) in rows) {
                        ComposeKeyValueRow(
                            label = label,
                            value = value,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tabular = true,
                        )
                    }
                }
            }
        }
        Box(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)) {
            ShareBar(share = row.float("share"), colors = colors)
        }
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeText(
                text = row.str("detailShare"),
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
        }
    }
}
