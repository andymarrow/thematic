package app.thematic.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import app.thematic.MainActivity
import app.thematic.R
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Prop
import app.thematic.core.Care
import app.thematic.core.CareState
import app.thematic.core.Need
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Portrait
import java.util.concurrent.Executors

/**
 * The home-screen widget: up to four friends wearing how they feel (grubby, round, hungry),
 * one word each, the streak, and one gentle line in their own voice. Tap a friend to open
 * their care page; tap anywhere else for the Care tab.
 */
class SquadWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        worker.execute { try { push(ctx, mgr, ids) } finally { pending.finish() } }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        onUpdate(ctx, mgr, intArrayOf(id))
    }

    companion object {
        private val worker = Executors.newSingleThreadExecutor()
        private val main = Handler(Looper.getMainLooper())
        private var app: Context? = null
        private val later = Runnable { app?.let { refreshNow(it) } }

        /** Care changed: redraw in a moment (many changes in a row become one redraw). */
        fun refreshSoon(ctx: Context) {
            app = ctx.applicationContext
            main.removeCallbacks(later)
            main.postDelayed(later, 1500)
        }

        fun refreshNow(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, SquadWidget::class.java))
            if (ids.isEmpty()) return
            worker.execute { push(ctx.applicationContext, mgr, ids) }
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            Store.init(ctx)
            val views = try { views(ctx) } catch (_: Throwable) { return }
            try { mgr.updateAppWidget(ids, views) } catch (_: Throwable) {}
        }

        private const val INK = 0xFF2B2235.toInt()
        private const val INK_DARK = 0xFFF4F1EA.toInt()
        private const val SOFT = 0xFF8A8296.toInt()
        private const val SOFT_DARK = 0xFFA59FB0.toInt()
        private const val HAPPY = 0xFF2FBF7F.toInt()

        private val slotIds = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3)
        private val imgIds = intArrayOf(R.id.img0, R.id.img1, R.id.img2, R.id.img3)
        private val nameIds = intArrayOf(R.id.name0, R.id.name1, R.id.name2, R.id.name3)
        private val wordIds = intArrayOf(R.id.word0, R.id.word1, R.id.word2, R.id.word3)

        /** One word and the face to go with it. */
        data class Mood(val word: String, val color: Int, val act: Act, val prop: Prop = Prop.NONE, val need: Need? = null)

        fun mood(c: CareState): Mood = when (c.mostUrgent()) {
            Need.FOOD -> Mood(if (c.food < 25f) "Starving" else "Hungry", Need.FOOD.hue.toInt(), Act.HUNGRY, need = Need.FOOD)
            Need.CLEAN -> Mood(if (c.clean < 25f) "Stinky" else "Grubby", Need.CLEAN.hue.toInt(), Act.SAD, need = Need.CLEAN)
            Need.FUN -> Mood("Bored", Need.FUN.hue.toInt(), Act.BORED, need = Need.FUN)
            Need.FIT -> Mood("Round", Need.FIT.hue.toInt(), Act.STUFFED, need = Need.FIT)
            null -> when {
                c.food >= 92f -> Mood("Stuffed", SOFT, Act.STUFFED)
                c.fun_ > 80f -> Mood("Thriving", HAPPY, Act.LOVE)
                else -> Mood("Happy", HAPPY, Act.IDLE)
            }
        }

        /** Builds the widget (also used by the screenshot test). */
        fun views(ctx: Context, now: Long = System.currentTimeMillis()): RemoteViews {
            val dark = Store.settings.value.theme in setOf("arcade", "street")
            val ink = if (dark) INK_DARK else INK
            val soft = if (dark) SOFT_DARK else SOFT
            val rv = RemoteViews(ctx.packageName, R.layout.widget_squad)
            rv.setInt(R.id.root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            rv.setInt(R.id.streak, "setBackgroundResource", if (dark) R.drawable.widget_pill_dark else R.drawable.widget_pill_light)
            rv.setTextColor(R.id.title, ink); rv.setTextColor(R.id.streak, ink); rv.setTextColor(R.id.message, soft)

            val members = Store.settings.value.squad.mapNotNull { it.member }.take(4)
            val states = members.map { Care.get(it.id, now) }
            val streak = Care.streakNow(now)
            val caredToday = Care.day(now) in Care.progress.value.days
            rv.setTextViewText(R.id.streak, "🔥 $streak")
            rv.setTextViewText(R.id.title, if (members.isEmpty()) "Thematic" else "My squad")

            // one line, in their own voice
            val urgent = members.indices.mapNotNull { i -> states[i].mostUrgent()?.let { i to it } }
                .minByOrNull { (i, n) -> if (n == Need.FIT) 60f else states[i].value(n) }
            rv.setTextViewText(R.id.message, when {
                members.isEmpty() -> "Pick a pack to meet your squad"
                urgent != null -> "${members[urgent.first].name}: ${states[urgent.first].wish().second}"
                !caredToday && streak > 0 -> "Any care today keeps your streak going"
                else -> "Everyone's happy ✨"
            })

            rv.setOnClickPendingIntent(R.id.root, open(ctx, "tab:care", 100))
            val px = 200
            for (i in 0 until 4) {
                if (i >= members.size) { rv.setViewVisibility(slotIds[i], if (members.isEmpty() && i > 0) View.GONE else View.INVISIBLE); continue }
                val m = members[i]; val c = states[i]; val mood = mood(c)
                rv.setViewVisibility(slotIds[i], View.VISIBLE)
                rv.setImageViewBitmap(imgIds[i], face(m, c, mood, px, dark))
                rv.setTextViewText(nameIds[i], m.name)
                rv.setTextColor(nameIds[i], ink)
                rv.setTextViewText(wordIds[i], mood.word)
                rv.setTextColor(wordIds[i], mood.color)
                val route = "care/${m.id}" + (mood.need?.let { "?mode=${it.name}" } ?: "")
                rv.setOnClickPendingIntent(slotIds[i], open(ctx, route, i))
            }
            return rv
        }

        /** The character on a soft disc of its pack colour, wearing its state. */
        private fun face(m: Member, c: CareState, mood: Mood, px: Int, dark: Boolean): Bitmap {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            val pack = Packs.all.firstOrNull { p -> p.members.any { it.id == m.id } }
            val tint = pack?.color ?: 0xFFFFD6E0.toInt()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint; alpha = if (dark) 70 else 150 }
            cv.drawCircle(px / 2f, px * 0.56f, px * 0.42f, paint)
            val ch = Portrait.snap(m, px, px, mood.act, mood.prop, dirt = c.dirt, chub = c.chub, fill = 0.56f, at = 0.5f)
            cv.drawBitmap(ch, 0f, 0f, null)
            ch.recycle()
            return b
        }

        private fun open(ctx: Context, route: String, code: Int): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
