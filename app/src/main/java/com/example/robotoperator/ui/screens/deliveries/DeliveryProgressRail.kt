package com.example.robotoperator.ui.screens.deliveries

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.DeliveryStepState
import com.example.robotoperator.data.model.deliverySteps
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate500
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberBorder

/**
 * Four step rail: PICKUP - LOADED - TRAVEL - DELIVERED.
 *
 * Finished steps are solid blue, the step the delivery waits on is amber and
 * the steps that have not started are plain outlines.
 */
@Composable
internal fun DeliveryProgressRail(
    delivery: Delivery,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        deliverySteps(delivery).forEach { step ->
            val background = when (step.state) {
                DeliveryStepState.DONE -> ActionBlue
                DeliveryStepState.CURRENT -> StatusAmberBg
                DeliveryStepState.TODO -> PureWhite
            }
            val foreground = when (step.state) {
                DeliveryStepState.DONE -> PureWhite
                DeliveryStepState.CURRENT -> Color(0xFF92400E)
                DeliveryStepState.TODO -> Slate500
            }
            val border = when (step.state) {
                DeliveryStepState.DONE -> ActionBlue
                DeliveryStepState.CURRENT -> StatusAmberBorder
                DeliveryStepState.TODO -> BorderHairline
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(background)
                    .border(1.dp, border, RoundedCornerShape(4.dp))
                    .padding(vertical = 4.dp)
                    .testTag("delivery_step_${step.label}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = step.label,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = foreground
                )
            }
        }
    }
}
