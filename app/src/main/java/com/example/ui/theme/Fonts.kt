package com.example.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R

/**
 * The three families of the SMART-MATE design system, bundled as local resources.
 *
 * Only the weights the design actually uses are bundled, so Compose never synthesises a fake
 * bold. Adding a weight means adding the file, not asking the renderer to fake it. Licence texts
 * ship in `assets/licenses`.
 */

/** Archivo — headings, metrics and titles. */
val ArchivoFamily = FontFamily(
    Font(R.font.archivo_semibold, FontWeight.SemiBold)
)

/** Commissioner — body copy and UI labels. */
val CommissionerFamily = FontFamily(
    Font(R.font.commissioner_regular, FontWeight.Normal),
    Font(R.font.commissioner_semibold, FontWeight.SemiBold)
)

/** Source Code Pro — telemetry values, IDs and other machine-readable text. */
val SourceCodeProFamily = FontFamily(
    Font(R.font.source_code_pro_medium, FontWeight.Medium),
    Font(R.font.source_code_pro_bold, FontWeight.Bold)
)
