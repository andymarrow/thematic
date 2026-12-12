package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.RectF
import app.thematic.character.Look
import app.thematic.character.Member
import app.thematic.character.Pose
import app.thematic.character.Prop
import app.thematic.character.Spot

enum class Mode { ENTER, PERCH, WALK, JUMP, FALL, DRAG, CLIMB, HIDDEN }

/** How a character holds on to its spot. */
enum class Perch {
    HANG,      // dangling below an icon by its paws
    NAP,       // lying in the status bar strip
    SIT,       // sitting on top of something (icon, keyboard, floor)
    CLING,     // stuck to a screen edge, peeking in
    ORBIT,     // playing around the camera hole
}

enum class Act(val label: String) {
    IDLE("Chilling"), SLEEP("Sleeping"), EAT("Snacking"), DANCE("Dancing"), WAVE("Waving"),
    CELEBRATE("Celebrating"), TIRED("Low battery"), EXHAUSTED("Running on empty"), ALERT("Alert!"),
    LOVE("In love"), DIZZY("Dizzy"), BORED("Bored"), HUNGRY("Hungry"), TYPE("Watching you type"),
    CHARGE("Charging"), SEARCH("Looking for signal"), SHIVER("Shivering"), POSE("Posing"),
    THINK("Thinking"), STRETCH("Stretching"), YAWN("Yawning"), PLAY("Playing"), GIGGLE("Giggling"),
    SIGN("Holding a sign"), DELIVER("Delivering"), SURPRISED("Surprised"), SAD("Sad"), SPIN("Spinning"),
    SWAT("Batting the camera"), PEEK("Peeking"), READ("Reading"), SIP("Coffee break"), STUCK("Help, I fell!"),
    BATH("Bath time"), WORKOUT("Working out"), STUFFED("Too full"),
}

class Pet(var member: Member, val index: Int) {
    val id get() = member.id
    var look: Look = member.look
    var spot: Spot = member.spot

    // position = point between the feet, in screen px
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var size = 120f          // px per character unit (current, animated)
    var targetSize = 120f
    var facing = 1f
    var appear = 0f          // 0..1 progress of the soft fade-in
    var vis = 0f             // 0..1 drawn opacity (fades, never pops)
    var appearDelay = 0f     // stagger before fading back in
    var teleport = false     // home moved while settled: fade out, fade in there
    var wandered = false     // knocked off its spot (fall, drag): hop back home
    var stranded = false     // fell off while the phone is held tilted: stays down, upset, until upright
    var strandT = 0f         // stagger before hopping home once the phone is upright again
    var unwantedT = 0f       // how long the host has wanted this one gone (filters one-frame blips)
    var dirt = 0f            // care: 0 clean .. 1 grubby
    var chub = 0f            // care: 0 fit .. 1 round

    var mode = Mode.HIDDEN
    var modeT = 0f
    var perch = Perch.SIT
    var anchorId: String? = null
    var iconId: String? = null       // app icon we're sitting on
    var clingSide = 1                // 1 right edge, -1 left edge
    var homeX = 0f
    var homeY = 0f
    var homeValid = false

    // jump arc
    var jx0 = 0f; var jy0 = 0f; var jx1 = 0f; var jy1 = 0f; var jDur = 0.5f; var jH = 0f
    var jumpSpin = 0f
    var landPerch: Perch? = null

    // walking
    var walkTo = 0f
    var walkSpeed = 0f
    var walkPhase = 0f
    var ledgeL = 0f
    var ledgeR = 0f

    // action layer
    var act = Act.IDLE
    var actT = 0f
    var actDur = 0f
    var actProp = Prop.NONE
    var actIcon: Bitmap? = null
    var actText: String? = null
    var actTint = 0
    var think = 2f
    var bubble: Bubble? = null

    // springs & life
    var swing = 0f; var swingV = 0f
    var squash = 0f; var squashV = 0f
    var tilt = 0f
    var spin = 0f
    var blinkIn = 2.5f
    var blink = 0f
    var lookX = 0f; var lookY = 0f
    var lookTX = 0f; var lookTY = 0f
    var fxTimer = 0f
    var recover = 0f

    // needs (0..100)
    var hunger = 85f
    var energy = 85f
    var joy = 75f
    var sinceTouch = 0f

    // dragging
    var dragX = 0f; var dragY = 0f
    var dragPrevX = 0f
    var dragVx = 0f

    val pose = Pose()
    val bounds = RectF()

    /** Approx top of the head on screen, for bubbles and food. */
    fun headY(): Float = when (perch) {
        Perch.HANG -> if (mode == Mode.PERCH) y - size * 0.95f else y - size * 0.85f
        Perch.CLING -> y - size * 0.4f
        else -> y - size * 0.85f
    }

    fun headX(): Float = when {
        mode == Mode.PERCH && perch == Perch.CLING -> x - clingSide * size * 0.5f
        else -> x
    }

    fun setAct(a: Act, dur: Float, prop: Prop = Prop.NONE, icon: Bitmap? = null, text: String? = null, tint: Int = 0) {
        act = a; actT = 0f; actDur = dur; actProp = prop; actIcon = icon; actText = text; actTint = tint
    }

    fun kick(amount: Float) { squashV += amount }
}
