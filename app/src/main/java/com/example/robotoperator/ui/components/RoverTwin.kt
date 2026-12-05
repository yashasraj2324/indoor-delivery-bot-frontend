package com.example.robotoperator.ui.components

import com.example.ui.theme.SourceCodeProFamily

import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.robotoperator.data.robot.RoverScene
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The rover's 3D twin.
 *
 * This is a native Compose port of the CSS-3D scene the firmware serves on its
 * own dashboard (`smartmate_main.ino`, the `PAGE` string): the same chassis,
 * cargo box, ultrasonic beam, wheels, floor grid and pose trail, with the same
 * animation maths.
 *
 * The scene is drawn on a canvas with a hand written perspective projection so
 * the result is identical on every frame and needs no browser.
 */
private object TwinColors {
    val Canvas = Color(0xFF050B17)
    val Grid = Color(0x3322D3EE)
    val GridBright = Color(0x6622D3EE)
    val Chassis = Color(0xFF10284D)
    val Deck = Color(0xFF16386B)
    val Cargo = Color(0xFFFBBF24)
    val Front = Color(0xFF0B1A33)
    val Sensor = Color(0xFF22D3EE)
    val Mast = Color(0xFF7F93B8)
    val Tip = Color(0xFFFB4B6B)
    val Beam = Color(0x9922D3EE)
    val BeamHit = Color(0x99FB4B6B)
    val Trail = Color(0x9922D3EE)
    val Muted = Color(0xFF7F93B8)
    val Text = Color(0xFFD6E4FF)
}

/** One face of a box, in the rover's local frame: X forward, Y up, Z lateral. */
private data class Face(
    val corners: List<Offset>,
    val colour: Color,
    val brightness: Float,
    val depth: Float
)

/** A point in the rover's world, in centimetres. */
private data class Vec3(val x: Float, val y: Float, val z: Float)

@Composable
fun RoverTwin(
    scene: RoverScene,
    modifier: Modifier = Modifier,
    showHud: Boolean = true
) {
    val currentScene by rememberUpdatedState(scene)

    var yaw by remember { mutableFloatStateOf(-28f) }
    var pitch by remember { mutableFloatStateOf(-24f) }
    var smoothX by remember { mutableFloatStateOf(0f) }
    var smoothY by remember { mutableFloatStateOf(0f) }
    var smoothHeading by remember { mutableFloatStateOf(0f) }
    var spin by remember { mutableFloatStateOf(0f) }
    var trail by remember { mutableStateOf<List<PointF>>(emptyList()) }
    var poseEpoch by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        var lastFrame = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (lastFrame == 0L) 16f else ((now - lastFrame) / 1_000_000f).coerceAtMost(60f)
                lastFrame = now
                val s = currentScene

                // The firmware smooths the pose so the twin glides between
                // reports: k = 1 - exp(-dt / 140).
                val k = 1f - exp(-dt / 140f)
                smoothX += (s.xCm - smoothX) * k
                smoothY += (s.yCm - smoothY) * k
                smoothHeading += (((s.headingDeg - smoothHeading + 540f) % 360f) - 180f) * k

                // Wheel speed follows the firmware's revolution time.
                val revolution = (0.95f - (s.speed - 100) / 155f * 0.65f).coerceAtLeast(0.2f)
                val direction = when (s.direction) {
                    "F" -> 1f
                    "B" -> -1f
                    else -> 0f
                }
                spin = (spin + direction * 360f / (revolution * 1000f) * dt) % 360f

                if (s.poseEpoch != poseEpoch) {
                    poseEpoch = s.poseEpoch
                    trail = emptyList()
                }
                val last = trail.lastOrNull()
                if (last == null || hypot(s.xCm - last.x, s.yCm - last.y) > 6f) {
                    trail = (trail + PointF(s.xCm, s.yCm)).takeLast(800)
                }
            }
        }
    }

    val density = LocalDensity.current
    Box(
        modifier = modifier
            .background(TwinColors.Canvas)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    yaw += dragAmount.x * 0.4f
                    pitch = (pitch - dragAmount.y * 0.3f).coerceIn(-70f, -4f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val camera = TwinCamera(
                center = Offset(size.width / 2f, size.height * 0.56f),
                focal = size.minDimension * 1.05f,
                distance = 320f,
                yaw = yaw,
                pitch = pitch
            )

            drawFloor(camera, smoothX, smoothY)
            drawTrail(camera, trail, smoothX, smoothY)
            drawRover(camera, currentScene, smoothHeading, spin)
        }

        if (showHud) {
            TwinHud(
                text = "FRONT RANGE\n${scene.frontCm.toInt()} cm",
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            )
            TwinHud(
                text = "SECOND RANGE\n${scene.sideCm.toInt()} cm",
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                alignRight = true
            )
            TwinHud(
                text = "DRAG TO ORBIT // PWM ${scene.speed}",
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            )
            TwinHud(
                text = "WHEELS ${wheelLabel(scene.direction)}",
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                alignRight = true
            )
        }
    }
}

private fun wheelLabel(direction: String): String {
    val left = if (direction == "F" || direction == "L") "▲" else if (direction == "B" || direction == "R") "▼" else "■"
    val right = if (direction == "F" || direction == "R") "▲" else if (direction == "B" || direction == "L") "▼" else "■"
    return "L$left R$right"
}

@Composable
private fun TwinHud(
    text: String,
    modifier: Modifier = Modifier,
    alignRight: Boolean = false
) {
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontSize = 10.sp,
            lineHeight = 16.sp,
            fontFamily = SourceCodeProFamily,
            fontWeight = FontWeight.Medium,
            color = TwinColors.Muted
        ),
        textAlign = if (alignRight) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start
    )
}

/** A perspective camera looking at the rover. */
private class TwinCamera(
    private val center: Offset,
    private val focal: Float,
    private val distance: Float,
    private val yaw: Float,
    private val pitch: Float
) {
    private val cosYaw = cos(yaw * PI / 180.0).toFloat()
    private val sinYaw = sin(yaw * PI / 180.0).toFloat()
    private val cosPitch = cos(pitch * PI / 180.0).toFloat()
    private val sinPitch = sin(pitch * PI / 180.0).toFloat()

    /** Projects a world point (cm). Returns null when it is behind the camera. */
    fun project(x: Float, y: Float, z: Float): Offset? {
        val x1 = x * cosYaw + z * sinYaw
        val z1 = -x * sinYaw + z * cosYaw
        val y2 = y * cosPitch - z1 * sinPitch
        val z2 = y * sinPitch + z1 * cosPitch
        val depth = distance + z2
        if (depth < 40f) return null
        return Offset(center.x + focal * x1 / depth, center.y - focal * y2 / depth)
    }

    fun depthOf(x: Float, y: Float, z: Float): Float {
        val z1 = -x * sinYaw + z * cosYaw
        return distance + (y * sinPitch + z1 * cosPitch)
    }
}

/** The grid the rover drives on, scrolling under it exactly like the firmware. */
private fun DrawScope.drawFloor(camera: TwinCamera, smoothX: Float, smoothY: Float) {
    val cell = 55f
    val half = 6
    for (i in -half..half) {
        val x = i * cell - smoothX
        val a = camera.project(x, 0f, -half * cell - smoothY)
        val b = camera.project(x, 0f, half * cell - smoothY)
        if (a != null && b != null) {
            drawLine(TwinColors.Grid, a, b, strokeWidth = 1f)
        }
        val c = camera.project(-half * cell - smoothX, 0f, x)
        val d = camera.project(half * cell - smoothX, 0f, x)
        if (c != null && d != null) {
            drawLine(TwinColors.Grid, c, d, strokeWidth = 1f)
        }
    }
}

/** The trail the rover left. */
private fun DrawScope.drawTrail(
    camera: TwinCamera,
    trail: List<PointF>,
    smoothX: Float,
    smoothY: Float
) {
    trail.forEach { point ->
        val p = camera.project(point.x - smoothX, 0f, point.y - smoothY) ?: return@forEach
        drawCircle(TwinColors.Trail, radius = 2.2f, center = p)
    }
}

/**
 * The rover itself: the same boxes, in the same colours, as the firmware's
 * dashboard.
 */
private fun DrawScope.drawRover(
    camera: TwinCamera,
    scene: RoverScene,
    heading: Float,
    spin: Float
) {
    val headingRad = heading * PI / 180.0
    val cosH = cos(headingRad).toFloat()
    val sinH = sin(headingRad).toFloat()

    fun world(lx: Float, ly: Float, lz: Float): Triple<Float, Float, Float> =
        Triple(lx * cosH + lz * sinH, ly, -lx * sinH + lz * cosH)

    val faces = mutableListOf<Face>()

    fun addBox(
        w: Float,
        h: Float,
        d: Float,
        lx: Float,
        ly: Float,
        lz: Float,
        colour: Color,
        alpha: Float = 1f
    ) {
        val hw = w / 2f
        val hh = h / 2f
        val hd = d / 2f
        val points = listOf(
            Vec3(lx - hw, ly - hh, lz - hd),
            Vec3(lx + hw, ly - hh, lz - hd),
            Vec3(lx + hw, ly - hh, lz + hd),
            Vec3(lx - hw, ly - hh, lz + hd),
            Vec3(lx - hw, ly + hh, lz - hd),
            Vec3(lx + hw, ly + hh, lz - hd),
            Vec3(lx + hw, ly + hh, lz + hd),
            Vec3(lx - hw, ly + hh, lz + hd)
        )
        val worldPoints = points.map { world(it.x, it.y, it.z) }
        fun add(indices: List<Int>, brightness: Float) {
            val corners = indices.map { worldPoints[it] }
            val projected = corners.map { camera.project(it.first, it.second, it.third) }
            if (projected.any { it == null }) return
            val depth = corners.fold(0f) { acc, corner ->
                acc + camera.depthOf(corner.first, corner.second, corner.third)
            } / corners.size
            faces += Face(
                corners = projected.map { it!! },
                colour = colour.copy(alpha = alpha),
                brightness = brightness,
                depth = depth
            )
        }
        // The firmware's faces: +Z and -Z lateral, +X and -X front and back,
        // +Y top, -Y bottom.
        add(listOf(0, 1, 2, 3), 1.0f)
        add(listOf(7, 6, 5, 4), 0.6f)
        add(listOf(1, 5, 6, 2), 0.8f)
        add(listOf(4, 0, 3, 7), 0.8f)
        add(listOf(3, 2, 6, 7), 1.25f)
        add(listOf(0, 1, 5, 4), 0.5f)
    }

    // Chassis, deck, front block, sensors, mast and antenna.
    addBox(176f, 20f, 98f, 0f, 0f, 0f, TwinColors.Chassis)
    addBox(126f, 6f, 84f, 0f, 13f, 0f, TwinColors.Deck)
    addBox(20f, 14f, 18f, 72f, 22f, 0f, TwinColors.Front)
    addBox(6f, 6f, 6f, 83f, 22f, 0f, TwinColors.Sensor)
    addBox(10f, 12f, 16f, 89f, 2f, -24f, TwinColors.Sensor, 0.9f)
    addBox(10f, 12f, 16f, 89f, 2f, 24f, TwinColors.Sensor, 0.9f)
    addBox(3f, 26f, 3f, -70f, 30f, 34f, TwinColors.Mast)
    addBox(7f, 7f, 7f, -70f, 46f, 34f, TwinColors.Tip)
    if (scene.carryingParcel) {
        addBox(58f, 32f, 52f, -22f, 32f, 0f, TwinColors.Cargo, 0.5f)
    }

    faces.sortByDescending { it.depth }
    faces.forEach { face ->
        val path = Path().apply {
            moveTo(face.corners[0].x, face.corners[0].y)
            face.corners.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path, face.colour.brighten(face.brightness))
    }

    // The ultrasonic beam, lying flat in front of the rover.
    val distance = if (scene.frontCm < 400f) scene.frontCm else 150f
    val beamLength = (distance * 1.1f).coerceAtMost(150f)
    val beamColour = if (scene.frontCm < scene.thresholdCm) TwinColors.BeamHit else TwinColors.Beam
    val beamCorners = listOf(
        Triple(92f, 30f, -30f),
        Triple(92f + beamLength, 30f, -30f),
        Triple(92f + beamLength, 30f, 30f),
        Triple(92f, 30f, 30f)
    ).map { world(it.first, it.second, it.third) }
    val beamProjected = beamCorners.map { camera.project(it.first, it.second, it.third) }
    if (beamProjected.none { it == null }) {
        val path = Path().apply {
            moveTo(beamProjected[0]!!.x, beamProjected[0]!!.y)
            beamProjected.drop(1).forEach { lineTo(it!!.x, it!!.y) }
            close()
        }
        drawPath(path, beamColour)
    }

    // The obstacle in front of the rover, when it is close.
    if (scene.frontCm < 110f) {
        val obstacle = world(100f + scene.frontCm * 1.1f, 6f, 0f)
        val size = 13f
        val corners = listOf(
            Triple(obstacle.first - size, obstacle.second - size, obstacle.third),
            Triple(obstacle.first + size, obstacle.second - size, obstacle.third),
            Triple(obstacle.first + size, obstacle.second + size, obstacle.third),
            Triple(obstacle.first - size, obstacle.second + size, obstacle.third)
        ).map { camera.project(it.first, it.second, it.third) }
        if (corners.none { it == null }) {
            val path = Path().apply {
                moveTo(corners[0]!!.x, corners[0]!!.y)
                corners.drop(1).forEach { lineTo(it!!.x, it!!.y) }
                close()
            }
            drawPath(path, TwinColors.Tip.copy(alpha = 0.55f))
        }
    }

    // The wheels: a dark disc with four spokes, turning with the rover.
    listOf(
        Triple(58f, -16f, -60f),
        Triple(58f, -16f, 60f),
        Triple(-58f, -16f, -60f),
        Triple(-58f, -16f, 60f)
    ).forEach { (lx, ly, lz) ->
        val centre = world(lx, ly, lz)
        val radius = 19f
        val disc = (0 until 16).map { index ->
            val angle = (spin + index * 22.5f) * PI / 180.0
            world(
                lx + cos(angle).toFloat() * radius,
                ly + sin(angle).toFloat() * radius,
                lz
            )
        }
        val projected = disc.map { camera.project(it.first, it.second, it.third) }
        if (projected.none { it == null }) {
            val path = Path().apply {
                moveTo(projected[0]!!.x, projected[0]!!.y)
                projected.drop(1).forEach { lineTo(it!!.x, it!!.y) }
                close()
            }
            drawPath(path, Color(0xFF0D1D36))
            // The cyan segments of the firmware's wheel graphic.
            for (spoke in 0 until 4) {
                val a0 = (spin + spoke * 90f) * PI / 180.0
                val a1 = (spin + spoke * 90f + 22f) * PI / 180.0
                val p0 = world(lx + cos(a0).toFloat() * radius, ly + sin(a0).toFloat() * radius, lz)
                val p1 = world(lx + cos(a1).toFloat() * radius, ly + sin(a1).toFloat() * radius, lz)
                val c0 = camera.project(p0.first, p0.second, p0.third)
                val c1 = camera.project(p1.first, p1.second, p1.third)
                if (c0 != null && c1 != null) {
                    drawLine(TwinColors.Sensor, c0, c1, strokeWidth = 4f)
                }
            }
        }
    }
}

/** Multiplies the colour, the way the firmware's brightness filter does. */
private fun Color.brighten(factor: Float): Color = Color(
    red = (red * factor).coerceIn(0f, 1f),
    green = (green * factor).coerceIn(0f, 1f),
    blue = (blue * factor).coerceIn(0f, 1f),
    alpha = alpha
)
