package app.thematic.engine

import app.thematic.character.Prop

/** Things that happen on the phone that characters react to. */
sealed class PhoneEvent {
    data class Battery(val level: Int, val charging: Boolean) : PhoneEvent()
    data object PowerConnected : PhoneEvent()
    data object PowerDisconnected : PhoneEvent()
    data class Network(val connected: Boolean, val wifi: Boolean) : PhoneEvent()
    data class Notification(val pkg: String, val label: String?, val category: AppCategory) : PhoneEvent()
    data class AppOpened(val pkg: String, val label: String?, val category: AppCategory) : PhoneEvent()
    data class AppTapped(val pkg: String) : PhoneEvent()
    data object HomeScreen : PhoneEvent()
    data object ScreenOn : PhoneEvent()
    data object ScreenOff : PhoneEvent()
    data object Unlocked : PhoneEvent()
    data class Music(val playing: Boolean) : PhoneEvent()
    data class Headphones(val on: Boolean) : PhoneEvent()
    data object Shake : PhoneEvent()
    data class Keyboard(val top: Float?) : PhoneEvent()
    data object Typing : PhoneEvent()
    data class Scrolling(val amount: Float) : PhoneEvent()
    data class Hour(val hour: Int) : PhoneEvent()
    data class Night(val night: Boolean) : PhoneEvent()
    data class Airplane(val on: Boolean) : PhoneEvent()
    data class PowerSave(val on: Boolean) : PhoneEvent()
    data object Doomscroll : PhoneEvent()
    data object Bored : PhoneEvent()
    data object Feed : PhoneEvent()
}

/** Rough app families so characters know what to bring along. */
enum class AppCategory(val prop: Prop, val tint: Int, val label: String) {
    SOCIAL(Prop.HEART, 0xFFFF4D8D.toInt(), "Social"),
    PHOTO_SOCIAL(Prop.CAMERA, 0xFFE1306C.toInt(), "Photos & stories"),
    MESSAGING(Prop.LETTER, 0xFF25D366.toInt(), "Messages"),
    EMAIL(Prop.LETTER, 0xFFEA4335.toInt(), "Email"),
    VIDEO(Prop.POPCORN, 0xFFFF0033.toInt(), "Video"),
    MUSIC(Prop.MUSIC, 0xFF1DB954.toInt(), "Music"),
    AI(Prop.SPARKLE, 0xFFD97757.toInt(), "AI"),
    CAMERA(Prop.CAMERA, 0xFF4A4060.toInt(), "Camera"),
    MAPS(Prop.MAP, 0xFF34A853.toInt(), "Maps"),
    GAMES(Prop.CONTROLLER, 0xFF9C7BF0.toInt(), "Games"),
    SHOPPING(Prop.BAG, 0xFFFF9900.toInt(), "Shopping"),
    FINANCE(Prop.COIN, 0xFFFFC93C.toInt(), "Money"),
    BROWSER(Prop.MAGNIFIER, 0xFF4285F4.toInt(), "Browser"),
    ART(Prop.PAINT, 0xFFE60023.toInt(), "Inspiration"),
    CALENDAR(Prop.CALENDAR, 0xFF4285F4.toInt(), "Calendar"),
    CLOCK(Prop.ALARM, 0xFFFF5A6E.toInt(), "Clock"),
    NOTES(Prop.PENCIL, 0xFFFFC93C.toInt(), "Notes"),
    READING(Prop.BOOK, 0xFF58CC02.toInt(), "Reading & learning"),
    FOOD(Prop.COOKIE, 0xFFFF3008.toInt(), "Food"),
    SETTINGS(Prop.WRENCH, 0xFF8A94A6.toInt(), "Settings"),
    PHONE(Prop.PHONE, 0xFF34A853.toInt(), "Calls"),
    WEATHER(Prop.UMBRELLA, 0xFF4FA3F7.toInt(), "Weather"),
    FITNESS(Prop.FLAG, 0xFFFF5A3C.toInt(), "Fitness"),
    OTHER(Prop.HEART, 0xFFFF7A9A.toInt(), "Apps");

    companion object {
        private val known: Map<String, AppCategory> = mapOf(
            "com.instagram.android" to PHOTO_SOCIAL,
            "com.instagram.barcelona" to SOCIAL,
            "com.snapchat.android" to PHOTO_SOCIAL,
            "com.facebook.katana" to SOCIAL,
            "com.facebook.lite" to SOCIAL,
            "com.facebook.orca" to MESSAGING,
            "com.whatsapp" to MESSAGING,
            "com.whatsapp.w4b" to MESSAGING,
            "org.telegram.messenger" to MESSAGING,
            "org.thoughtcrime.securesms" to MESSAGING,
            "com.google.android.apps.messaging" to MESSAGING,
            "com.samsung.android.messaging" to MESSAGING,
            "com.discord" to MESSAGING,
            "com.viber.voip" to MESSAGING,
            "com.twitter.android" to SOCIAL,
            "com.zhiliaoapp.musically" to VIDEO,
            "com.ss.android.ugc.trill" to VIDEO,
            "com.reddit.frontpage" to SOCIAL,
            "com.linkedin.android" to SOCIAL,
            "com.pinterest" to ART,
            "com.tumblr" to SOCIAL,
            "com.bereal.ft" to PHOTO_SOCIAL,
            "com.google.android.gm" to EMAIL,
            "com.microsoft.office.outlook" to EMAIL,
            "com.samsung.android.email.provider" to EMAIL,
            "com.yahoo.mobile.client.android.mail" to EMAIL,
            "ch.protonmail.android" to EMAIL,
            "com.google.android.youtube" to VIDEO,
            "com.netflix.mediaclient" to VIDEO,
            "com.disney.disneyplus" to VIDEO,
            "tv.twitch.android.app" to VIDEO,
            "com.amazon.avod.thirdpartyclient" to VIDEO,
            "com.spotify.music" to MUSIC,
            "com.google.android.apps.youtube.music" to MUSIC,
            "com.apple.android.music" to MUSIC,
            "com.soundcloud.android" to MUSIC,
            "deezer.android.app" to MUSIC,
            "com.anthropic.claude" to AI,
            "com.openai.chatgpt" to AI,
            "com.google.android.apps.bard" to AI,
            "com.microsoft.copilot" to AI,
            "ai.perplexity.app.android" to AI,
            "com.google.android.GoogleCamera" to CAMERA,
            "com.sec.android.app.camera" to CAMERA,
            "com.android.camera" to CAMERA,
            "com.oplus.camera" to CAMERA,
            "com.google.android.apps.maps" to MAPS,
            "com.waze" to MAPS,
            "com.ubercab" to MAPS,
            "com.amazon.mShop.android.shopping" to SHOPPING,
            "com.alibaba.aliexpresshd" to SHOPPING,
            "com.einnovation.temu" to SHOPPING,
            "com.shein.android" to SHOPPING,
            "com.google.android.apps.photos" to ART,
            "com.google.android.calendar" to CALENDAR,
            "com.google.android.deskclock" to CLOCK,
            "com.sec.android.app.clockpackage" to CLOCK,
            "com.google.android.keep" to NOTES,
            "notion.id" to NOTES,
            "com.duolingo" to READING,
            "com.amazon.kindle" to READING,
            "com.ubercab.eats" to FOOD,
            "com.dd.doordash" to FOOD,
            "com.android.settings" to SETTINGS,
            "com.google.android.dialer" to PHONE,
            "com.samsung.android.dialer" to PHONE,
            "com.android.chrome" to BROWSER,
            "org.mozilla.firefox" to BROWSER,
            "com.brave.browser" to BROWSER,
            "com.sec.android.app.sbrowser" to BROWSER,
            "com.strava" to FITNESS,
            "com.google.android.apps.fitness" to FITNESS,
            "com.paypal.android.p2pmobile" to FINANCE,
            "com.squareup.cash" to FINANCE,
        )

        /** Pick a category from a package name and (optionally) Android's own app category. */
        fun of(pkg: String?, androidCategory: Int = -1): AppCategory {
            if (pkg == null) return OTHER
            known[pkg]?.let { return it }
            val p = pkg.lowercase()
            return when {
                "camera" in p -> CAMERA
                "mail" in p -> EMAIL
                "messag" in p || "chat" in p || "sms" in p -> MESSAGING
                "music" in p || "radio" in p || "podcast" in p -> MUSIC
                "video" in p || "tv" in p || "movie" in p -> VIDEO
                "map" in p || "navi" in p -> MAPS
                "bank" in p || "wallet" in p || "pay" in p -> FINANCE
                "shop" in p || "store" in p -> SHOPPING
                "game" in p || "games" in p -> GAMES
                "weather" in p -> WEATHER
                "calendar" in p -> CALENDAR
                "clock" in p || "alarm" in p -> CLOCK
                "note" in p -> NOTES
                "gallery" in p || "photo" in p -> ART
                "browser" in p -> BROWSER
                "dialer" in p || "phone" in p || "contacts" in p -> PHONE
                "fit" in p || "health" in p -> FITNESS
                "food" in p || "eats" in p -> FOOD
                else -> when (androidCategory) {
                    0 -> GAMES; 1 -> MUSIC; 2 -> VIDEO; 3 -> ART; 4 -> SOCIAL; 5 -> READING; 6 -> MAPS; 7 -> NOTES
                    else -> OTHER
                }
            }
        }
    }
}
