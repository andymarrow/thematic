package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.RectF
import app.thematic.character.Look
import app.thematic.character.Member
import app.thematic.character.Pose
import app.thematic.character.Prop
import app.thematic.character.Spot

enum class Mode { ENTER, PERCH, WALK, JUMP, FALL, DRAG, CLIMB, SHIMMY, MANTLE, FLOAT, HIDDEN }

/** One paw holding on to a real place on screen (px). Moves to a new hold with a quick reach. */
class Paw {
    var on = false
    var x = 0f; var y = 0f        // where it is now
    var fx = 0f; var fy = 0f      // reaching from
    var tx = 0f; var ty = 0f      // reaching to
    var t = 1f                    // 0..1 reach progress (1 = holding)
    var dur = 0.17f               // how long this reach takes (s)
    fun hold(px: Float, py: Float) { on = true; x = px; y = py; fx = px; fy = py; tx = px; ty = py; t = 1f }
    fun reach(px: Float, py: Float, time: Float = 0.17f) { fx = x; fy = y; tx = px; ty = py; t = 0f; dur = time }
    val reaching get() = t < 1f
}

/** How a character holds on to its spot. */
enum class Perch {
    HANG,      // dangling below an icon by its paws
    NAP,       // lying in the status bar strip
    SIT,       // sitting on top of something (icon, keyboard, floor)
    CLING,     // stuck to a screen edge, peeking in
    ORBIT,     // playing around the camera hole
}

/** Moments worth a sound (on the Mac): poked, picked up, flung, landed, loved, a hop, a bit of magic, new clothes. */
enum class Cue { POKE, GRAB, FLING, LAND, LOVE, HOP, SPARKLE, WEAR }

enum class Act(val label: String) {
    IDLE("Chilling"), SLEEP("Sleeping"), EAT("Snacking"), DANCE("Dancing"), WAVE("Waving"),
    CELEBRATE("Celebrating"), TIRED("Low battery"), EXHAUSTED("Running on empty"), ALERT("Alert!"),
    LOVE("In love"), DIZZY("Dizzy"), BORED("Bored"), HUNGRY("Hungry"), TYPE("Watching you type"),
    CHARGE("Charging"), SEARCH("Looking for signal"), SHIVER("Shivering"), POSE("Posing"),
    THINK("Thinking"), STRETCH("Stretching"), YAWN("Yawning"), PLAY("Playing"), GIGGLE("Giggling"),
    SIGN("Holding a sign"), DELIVER("Delivering"), SURPRISED("Surprised"), SAD("Sad"), SPIN("Spinning"),
    SWAT("Batting the camera"), PEEK("Peeking"), READ("Reading"), SIP("Coffee break"), STUCK("Help, I fell!"),
    BATH("Bath time"), WORKOUT("Working out"), STUFFED("Too full"), GIFT("Showing off a gift"),
    // together with a friend
    KICK("Playing football"), STIR("Cooking"), TASTE("Tasting"), HUG("Hugging"), CHASE("Playing tag"),
    HIGHFIVE("High five"), CHAT("Chatting"), SULK("Sulking"), POUR("Making coffee"),
    // a move learned in the Mac's Mall (the engine's [Engine.choreo] poses it)
    MOVE("Showing off a move"),
}

class Pet(var member: Member, val index: Int) {
    val id get() = member.id
    var look: Look = member.look
    var spot: Spot = member.spot
    /** 0..1: how loud its voice is right now, while it talks with you out loud: the mouth opens as wide (Talk). */
    var talk = 0f
    /** This character's own size on top of the size picked for everyone: 1 is the usual. */
    var grow = 1f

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
    /** Seconds they stay where they are and don't wander off (a Mac's typing buddy keeps its seat). */
    var stayFor = 0f

    // getting around (see Nav): what we're on and whether we're on our way somewhere
    var surface = Surf.FLOOR
    var surfId: String? = null
    var stance = Perch.SIT           // how it holds on right now (the perch, or what the trip calls for)
    var travel = false
    var legWait = 0f                 // a breath between legs of a trip
    var walkY = 0f
    var snapBack = false             // arms snapping back after a pull
    var restSurf = Surf.AIR          // what a fall came to rest on
    var byHand = false               // this fall began in someone's hand (let go or thrown), not knocked off
    var restId: String? = null
    var tripT = 0f
    var legs = 0
    var landSurf = Surf.FLOOR        // where the current hop lands
    var landId: String? = null
    var jPre = 0f                    // anticipation crouch before a hop
    var leapGrab = false             // this jump ends hanging from the bar
    var climbSide = 1
    var climbT = 0f        // time into the current reach-and-pull
    var climbU = 0f        // 0..1 through it (poses read this)
    var climbY0 = 0f       // where this pull started
    var climbFrom = 0f     // where the whole climb started
    var climbRest = 0f     // catching a breath halfway up a long climb
    var climbRested = false
    var wallLean = 0f      // animals: how far they've reared up onto the wall (degrees, eases to 90)
    var mantleDir = 1                // 1 pull up into the status bar, -1 lower down to hang
    var mantleX = 0f; var mantleY0 = 0f; var mantleY1 = 0f
    var gripX = 0f; var gripY = 0f   // the hold we hang from (px)
    var gripHalf = 0.2f              // half the distance between the paws on the bar (units)
    val pawL = Paw()
    val pawR = Paw()
    var balloon = 0f                 // 0..1 balloon inflated (floating home)
    var floatX = 0f; var floatY = 0f
    var flyCape = false              // heroes fly instead of floating
    var flyWings = false             // winged animals fly with real wingbeats
    var floatD = 0f                  // how far the flight still has to go (px)
    var nextGift = 0.0               // engine clock: when the gift next shows
    var giftAlpha = 1f              // a blink fades the creature out and back
    var giftStep = 0
    /** A trick borrowed for one go (a rare move from the Mac's Mall), whatever its own gift is. */
    var giftNow: app.thematic.character.Gift? = null
    /** Which learned move [Act.MOVE] is showing. */
    var moveId = ""                 // one-off moments inside a gift (the bolt lands, the stars puff)
    var giftScale = 1f               // Giant / Tiny: drawn this much bigger or smaller
    var giftDx = 0f; var giftDy = 0f // Teleport / Zoom / Tiny: drawn this far from where it really is (px)
    var teleDx = 0f                  // Teleport: where it pops up (px from where it lives)
    var copies = 0f                  // Copies: 0..1 how far out the two copies have stepped
    val trailX = FloatArray(4); val trailY = FloatArray(4); var trailT = 0f  // Zoom: where it just was
    var still = false                // time stands still for this one (someone's Freeze time)
    var stillAt = 0f                 // the moment it stopped (drawn as it was then)
    var giftSX = 1f                  // Stretch: drawn this much longer (and a bit flatter)
    var frozenAt = -1f               // Stone: drawn at this moment while it's a statue (-1: not)
    var shapeNo = 0                  // Shapeshift: which thing it turned into last
    var homeSize = 120f
    var homeSurf = Surf.FLOOR
    var homeId: String? = null
    // free roam: a place picked for fun, visited for a while
    var roam: Goal? = null
    var roamPerch = Perch.SIT
    var roamT = 0f
    // doing something with a friend (see Together.kt)
    var meet: Meet? = null
    var meetHidden = false           // inside the play-fight cloud
    var meetLean = 0f                // lean towards the friend (degrees, +right)
    var meetLift = 0f                // a little hop (units)

    // tumbling (falls)
    var ang = 0f; var angV = 0f      // body rotation (rad)
    var restT = 0f
    var bounces = 0
    var impact = 0f
    var getUp = 0f                   // 1 -> 0 while righting itself after a tumble
    var getUpFrom = 0f
    val ghost = HashSet<String>()    // icons we were dropped inside of: ignored until we're out

    // dragging
    var pull = false                 // dragged while hanging: arms stretch, then let go
    var dragX = 0f; var dragY = 0f
    var dragPrevX = 0f
    /** Where the finger holds the body (px above the feet), kept for the whole drag so nothing jumps. */
    var grabOff = 0f
    // smoothed on-screen velocity (px/s), whatever moved them: capes and scarves trail against it
    var lastX = Float.NaN; var lastY = Float.NaN
    var velX = 0f; var velY = 0f
    var dragVx = 0f

    val pose = Pose()
    val bounds = RectF()

    /** Approx top of the head on screen, for bubbles and food. */
    fun headY(): Float = when (stance) {
        Perch.HANG -> if (mode == Mode.PERCH || mode == Mode.SHIMMY) y - size * 0.95f else y - size * 0.85f
        Perch.CLING -> y - size * 0.4f
        else -> y - size * 0.85f
    }

    fun headX(): Float = when {
        mode == Mode.PERCH && stance == Perch.CLING -> x - clingSide * size * 0.5f
        else -> x
    }

    fun setAct(a: Act, dur: Float, prop: Prop = Prop.NONE, icon: Bitmap? = null, text: String? = null, tint: Int = 0) {
        act = a; actT = 0f; actDur = dur; actProp = prop; actIcon = icon; actText = text; actTint = tint
    }

    fun kick(amount: Float) { squashV += amount }
}
