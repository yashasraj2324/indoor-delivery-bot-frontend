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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.model.Delivery
import com.example.robotoperator.data.model.DeliveryStepState
import com.example.robotoperator.data.model.deliverySteps
import com.example.ui.theme.*

/**
 * Four step rail: BOOKED - TRAVEL - VERIFY - RETURN (PICKUP - LOADED - TRAVEL - DELIVERED when a delivery has a pickup leg).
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
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        deliverySteps(delivery).forEach { step ->
            val background = when (step.state) {
                DeliveryStepState.DONE -> ActionBlue
                DeliveryStepState.CURRENT -> StatusAmberBg
                DeliveryStepState.TODO -> PureWhite
            }
            val foreground = when (step.state) {
                DeliveryStepState.DONE -> PureWhite
                DeliveryStepState.CURRENT -> OnWarningContainer
                DeliveryStepState.TODO -> TextSecondary
            }
            val border = when (step.state) {
                DeliveryStepState.DONE -> ActionBlue
                DeliveryStepState.CURRENT -> StatusAmberBorder
                DeliveryStepState.TODO -> BorderHairline
            }
            val shape = RoundedCornerShape(Radius.xs)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(background)
                    .border(1.dp, border, shape)
                    .padding(vertical = Spacing.xs)
                    .testTag("delivery_step_${step.label}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = step.label,
                    style = SmartMateType.labelMono,
                    color = foreground
                )
            }
        }
    }
}
