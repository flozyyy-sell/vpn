package com.example.myvpn

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import eightbitlab.com.blurview.BlurView
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }
    private var links = mutableListOf<String>()
    private var subs = mutableListOf<SubEntry>()
    private val pings = mutableMapOf<String, String>()
    private var selected = 0
    private var inSettings = false
    private var note: String? = null
    private var tab = 0; private var more = 0; private var sort = 0; private var shown = -1
    private val h2 = android.os.Handler(android.os.Looper.getMainLooper())
    private var btnOff = 0; private var btnOn = 0
    private val pingMs = HashMap<String, Int>(); private val pingTv = HashMap<String, TextView>()
    private val cache = HashMap<String, Server?>()
    private val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
    private val left = java.util.concurrent.atomic.AtomicInteger()
    private fun srv(l: String) = cache.getOrPut(l) { parseLink(l) }
    private val svcMs = HashMap<String, Int>()
    private val services = listOf("YouTube" to "www.youtube.com", "TikTok" to "www.tiktok.com", "Roblox" to "www.roblox.com",
        "Discord" to "discord.com", "Telegram" to "web.telegram.org", "Instagram" to "www.instagram.com", "WhatsApp" to "web.whatsapp.com",
        "Steam" to "store.steampowered.com", "Twitch" to "www.twitch.tv", "Spotify" to "open.spotify.com", "Netflix" to "www.netflix.com",
        "ChatGPT" to "chatgpt.com", "Epic Games / Fortnite" to "www.epicgames.com", "Supercell (Brawl Stars)" to "supercell.com",
        "HoYoverse (Genshin)" to "genshin.hoyoverse.com", "Google" to "www.google.com", "Cloudflare" to "1.1.1.1")
    private var web: WebView? = null
    private var uaField: EditText? = null
    private var bg = 0; private var card = 0; private var tx = 0; private var dim = 0; private var ac = 0; private var ink = 0
    private var th: Th = Th("", "#FFFFFF", "#000000", "#111111")

    // Every glass surface of the current screen; the backdrop animation asks them to redraw.
    private val glassList = ArrayList<GlassDrawable>()

    // Tab switch animation: which way the new page slides in from, and whether to stagger its cards.
    private var slideDir = 1
    private var enterAnim = false

    private val themes = listOf(
        // Spotify: #121212 + #181818, green capsule buttons with black text, green tint at the top
        Th("Spotify", "#1ED760", "#121212", "#181818", rs = 0.8f, pillRound = true,
            dm = "#B3B3B3", ink = "#000000", font = "sans-serif-medium", fx = false, tint = 0.16f),
        // DotiFy: pure black and white, flat (the only theme without glass)
        Th("DotiFy", "#FFFFFF", "#000000", "#121212", glass = false, rs = 0.85f, pillRound = true,
            dm = "#8A8A8A", ink = "#000000", font = "sans-serif-medium", fx = false),
        // Yandex Music: black with the yellow accent (not red)
        Th("Яндекс Музыка", "#FFDB4D", "#0B0B0B", "#1C1C1E", rs = 1.1f,
            dm = "#8E8E93", ink = "#000000", fx = false),
        // INS: black with the Instagram gradient on accent controls
        Th("INS", "#E1306C", "#000000", "#121212", rs = 1.0f,
            dm = "#A8A8A8", ink = "#FFFFFF", fx = false, grad = listOf("#962FBF", "#D62976", "#FA7E1E")),
        Th("Ocean", "#38D5E8", "#061116", "#11242C", font = "sans-serif-light"),
        Th("Graphite", "#C2CDD8", "#0B0F14", "#1A222B"),
        Th("Lavender", "#C4A7FF", "#0D0A16", "#1D1830"),
        Th("Sunset", "#FFAD70", "#140B08", "#291A14"),
        Th("Winter", "#BCEBFF", "#06111B", "#14283A"),
        Th("WHITE SERPENT / OUROBOROS", "#F5F5F5", "#030303", "#151515"),
        Th("Ember", "#FF7A3D", "#120805", "#2A140C", fxKind = "embers"),
        Th("Sakura", "#FF9EC4", "#140A10", "#2B1520", fxKind = "petals"),
        Th("Matrix", "#2BFF88", "#020A05", "#0B1A10", font = "monospace", fxKind = "rain"),
        Th("Galaxy", "#9B8CFF", "#05030F", "#150F2E", fxKind = "stars"),
        Th("Aurora", "#5CFFC8", "#031210", "#0C2A27", fxKind = "fireflies"),
        Th("Lagoon", "#4DC3FF", "#03101A", "#0C2A3D", fxKind = "bubbles"))
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private var quickConnectPending = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        links = prefs.getString("links", "")!!.lines().filter { it.isNotBlank() }.toMutableList()
        subs = SubStore.load(prefs)
        selected = prefs.getInt("selected", 0)
        if (!prefs.contains("language")) prefs.edit().putString("language", "ru").apply()
        sort = prefs.getInt("sort", 0)
        quickConnectPending = intent?.getBooleanExtra("quick_connect", false) == true
        checkUpdate(false)
        if (prefs.getBoolean("autosub", false) && subs.isNotEmpty()) {
            h.postDelayed({ refreshSubs(subs.toList(), true) }, 1200)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("quick_connect", false)) {
            quickConnectPending = true
            if (hasWindowFocus()) h.post {
                if (quickConnectPending && hasWindowFocus()) {
                    quickConnectPending = false
                    toggle()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        TunnelService.onChange = { runOnUiThread { build() } }
        build()
        if (quickConnectPending) h.post {
            if (quickConnectPending) {
                quickConnectPending = false
                toggle()
            }
        }
    }
    override fun onPause() { saveUa(); h.removeCallbacksAndMessages(null); h2.removeCallbacksAndMessages(null); TunnelService.onChange = null; super.onPause() }
    @Deprecated("") override fun onBackPressed() {
        if (tab == 1 && more == 0 && web?.canGoBack() == true) web?.goBack()
        else if (tab != 0) { slideDir = -1; tab = 0; build() } else super.onBackPressed()
    }

    private fun hapticsOn() = prefs.getBoolean("haptics", true)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun save() = prefs.edit().putString("links", links.joinToString("\n")).putInt("selected", selected).apply()
    private fun saveSubs() = SubStore.save(prefs, subs)
    private fun saveUa() { uaField?.let { prefs.edit().putString("ua", it.text.toString()).apply() } }
    private fun hwid() = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)
        ?: prefs.getString("rid", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("rid", it).apply() }

    /** Flat rounded rectangle / oval. Accent fills use the theme gradient when it has one (INS). */
    private fun solid(c: Int, rDp: Int, oval: Boolean = false, ringColor: Int = 0): GradientDrawable {
        val g = th.grad
        return GradientDrawable().apply {
            if (oval) shape = GradientDrawable.OVAL else cornerRadius = dp(rDp).toFloat()
            if (g != null && c == ac) {
                orientation = GradientDrawable.Orientation.LEFT_RIGHT
                setColors(g.map { Color.parseColor(it) }.toIntArray())
            } else setColor(c)
            if (ringColor != 0) setStroke(dp(if (ringColor == ac) 2 else 1), ringColor)
        }
    }

    /**
     * Surface background. Every theme except DotiFy gets liquid glass,
     * DotiFy stays flat.
     */
    private fun bgd(c: Int, r: Int = 16, stroke: Int = 0, oval: Boolean = false): Drawable {
        if (r <= 6) return solid(c, r)
        val ringColor = if (stroke != 0 && (stroke == ac || Color.alpha(stroke) >= 100)) stroke else 0
        val rr = if (r in 12..40) (r * th.rs).toInt().coerceAtLeast(6) else r
        if (!th.glass) return solid(c, rr, oval, stroke)
        val accentFill = c == ac
        val tint = if (accentFill) Color.argb(215, Color.red(c), Color.green(c), Color.blue(c)) else c
        return GlassDrawable(tint, dp(rr).toFloat(), oval, ringColor, resources.displayMetrics.density, accentFill).also {
            glassList.add(it)
        }
    }

    private fun autoInk(c: Int): Int {
        val l = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
        return if (l > 0.62f) Color.parseColor("#0B0F14") else Color.WHITE
    }

    private fun frameBackground(): Drawable {
        val g = th.grad
        return when {
            g != null -> GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(blend(bg, Color.parseColor(g[0]), 0.26f), bg, blend(bg, Color.parseColor(g[2]), 0.20f)))
            th.tint > 0f -> GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(blend(bg, ac, th.tint), bg, bg))
            th.glass -> GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, blend(bg, ac, 0.13f), bg))
            else -> ColorDrawable(bg)
        }
    }

    /** Colours of the blobs floating behind the glass, taken from the theme. */
    private fun blobPalette(): IntArray {
        val g = th.grad
        if (g != null) {
            val c0 = Color.parseColor(g[0])
            val c1 = Color.parseColor(g[1])
            val c2 = Color.parseColor(g[2])
            return intArrayOf(c0, c1, c2, blend(c0, c2, 0.5f), c1)
        }
        val hsv = FloatArray(3)
        Color.colorToHSV(ac, hsv)
        val grey = hsv[1] < 0.18f
        val hues = if (grey) floatArrayOf(215f, 262f, 190f, 300f, 235f)
            else floatArrayOf(hsv[0], (hsv[0] + 38f) % 360f, (hsv[0] + 322f) % 360f, (hsv[0] + 170f) % 360f, (hsv[0] + 95f) % 360f)
        val s = if (grey) 0.38f else 0.62f
        val v = if (grey) 0.44f else 0.52f
        return IntArray(5) { Color.HSVToColor(floatArrayOf(hues[it], s, v)) }
    }

    /** Soft press feedback: shrinks a little under the finger and springs back. */
    private fun press(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(110)
                    .setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(300)
                    .setInterpolator(OvershootInterpolator(2.4f)).start()
            }
            false
        }
    }

    private fun localized(s: String): String {
        val lang = prefs.getString("language", "ru") ?: "ru"
        if (lang == "ru") return s
        val en = mapOf(
            "Настройки" to "Settings", "Оформление" to "Appearance", "Готовые темы" to "Presets",
            "Ввести промокод" to "Enter promo code", "Язык" to "Language", "Подключение" to "Connection",
            "Приложения без VPN" to "Apps bypassing VPN", "Белые списки" to "Allowlist / DPI",
            "Фрагментация TLS" to "TLS fragmentation", "Обновление" to "Updates", "Проверить обновления" to "Check for updates",
            "Данные" to "Data", "Сохранить в файл" to "Export backup", "Восстановить" to "Restore backup",
            "Скопировать HWID" to "Copy HWID", "Вставить" to "Paste", "Обновить" to "Refresh",
            "Пинг" to "Ping", "Лучший" to "Best", "Подключить" to "Connect", "Отключить" to "Disconnect",
            "Защищено" to "Protected", "Не подключено" to "Not connected", "Системная" to "System",
            "Светлая" to "Light", "Тёмная" to "Dark", "Исключено приложений:" to "Apps bypassed:",
            "Сохранить" to "Save", "Отмена" to "Cancel", "Активировать" to "Activate", "Промокод" to "Promo code",
            "Вставить ключ или ссылку подписки и нажать «Вставить». Сервер удаляется долгим нажатием." to "Paste a key or subscription link using Paste. Long-press a server to remove it.",
            "Как есть" to "As is", "По пингу" to "By ping", "По имени" to "By name", "Улучшения" to "Upgrades",
            "Telegram" to "Telegram", "Ещё" to "More", "Мой IP" to "My IP",
            "Отклик" to "Feedback", "Виброотклик" to "Haptic feedback",
            "Подписки" to "Subscriptions", "Серверы" to "Servers", "Вручную" to "Manual", "Ссылка" to "Link",
            "Удалить" to "Delete", "Автообновление при запуске" to "Auto-update on launch",
            "Скопировано" to "Copied", "Нажмите, чтобы узнать" to "Tap to check", "нет ответа" to "No response",
            "Ни один сервер не отвечает. Возможно, включены белые списки: нужен сервер с разрешённым IP/SNI" to "No server responded. Check the server IP/SNI allowlist.",
            "Сначала добавьте и выберите сервер" to "Add and select a server first", "Сначала вставьте ссылку подписки" to "Paste a subscription link first",
            "Загружаю подписку…" to "Loading subscription…", "Не удалось загрузить подписку" to "Could not load subscription",
            "Обновления ставятся поверх, удалять приложение не нужно." to "Updates install over the current app; no need to uninstall.",
            "Проверить всё" to "Check all", "Список исключений сохранён. Переподключи VPN, чтобы применить его." to "Bypass list saved. Reconnect VPN to apply it.",
            "Зимняя тема открыта ❄" to "Winter theme unlocked ❄", "Такого промокода нет" to "Invalid promo code",
            "❄ Зимняя тема открыта — снег во всех разделах" to "❄ Winter theme unlocked — snow in every section",
            "User-Agent при загрузке подписки" to "Subscription User-Agent", "До " to "Until ",
            "Дробит TLS-рукопожатие, помогает против DPI. Сам по себе белые списки не обходит: нужен сервер с разрешённым IP или SNI." to "Splits the TLS handshake to help against DPI. It does not bypass allowlists by itself; the server IP or SNI must be allowed.",
            "Идентификатор устройства. Подписка получает его в заголовке x-hwid, чтобы провайдер мог ограничивать число устройств." to "Device identifier sent in the x-hwid header so your provider can limit device count.",
            "Скопируйте ключ или ссылку подписки и нажмите «Вставить». Сервер удаляется долгим нажатием." to "Paste a key or subscription link with Paste. Long-press a server to remove it."
        )
        val nl = mapOf(
            "Настройки" to "Instellingen", "Оформление" to "Weergave", "Готовые темы" to "Thema's",
            "Ввести промокод" to "Promocode invoeren", "Язык" to "Taal", "Подключение" to "Verbinding",
            "Приложения без VPN" to "Apps buiten VPN", "Белые списки" to "Allowlist / DPI",
            "Фрагментация TLS" to "TLS-fragmentatie", "Обновление" to "Updates", "Проверить обновления" to "Controleren op updates",
            "Данные" to "Gegevens", "Сохранить в файл" to "Back-up opslaan", "Восстановить" to "Herstellen",
            "Скопировать HWID" to "HWID kopiëren", "Вставить" to "Plakken", "Обновить" to "Vernieuwen",
            "Пинг" to "Ping", "Лучший" to "Beste", "Подключить" to "Verbinden", "Отключить" to "Verbreken",
            "Защищено" to "Beveiligd", "Не подключено" to "Niet verbonden", "Системная" to "Systeem",
            "Светлая" to "Licht", "Тёмная" to "Donker", "Сохранить" to "Opslaan", "Отмена" to "Annuleren",
            "Активировать" to "Activeren", "Промокод" to "Promocode", "Как есть" to "Zoals het is",
            "По пингу" to "Op ping", "По имени" to "Op naam", "Улучшения" to "Upgrades",
            "Telegram" to "Telegram", "Ещё" to "Meer", "Мой IP" to "Mijn IP",
            "Отклик" to "Feedback", "Виброотклик" to "Haptische feedback",
            "Подписки" to "Abonnementen", "Серверы" to "Servers", "Вручную" to "Handmatig", "Ссылка" to "Link",
            "Удалить" to "Verwijderen", "Автообновление при запуске" to "Automatisch bijwerken bij start",
            "Скопировано" to "Gekopieerd", "Нажмите, чтобы узнать" to "Tik om te controleren",
            "нет ответа" to "Geen antwoord", "Сначала добавьте и выберите сервер" to "Voeg eerst een server toe en selecteer deze",
            "Сначала вставьте ссылку подписки" to "Plak eerst een abonnementlink", "Загружаю подписку…" to "Abonnement laden…",
            "Не удалось загрузить подписку" to "Abonnement laden mislukt", "Проверить всё" to "Alles controleren",
            "Список исключений сохранён. Переподключи VPN, чтобы применить его." to "Uitzonderingen opgeslagen. Verbind opnieuw met VPN om toe te passen.",
            "Зимняя тема открыта ❄" to "Winterthema ontgrendeld ❄", "Такого промокода нет" to "Ongeldige promocode",
            "❄ Зимняя тема открыта — снег во всех разделах" to "❄ Winterthema ontgrendeld — sneeuw in alle secties",
            "User-Agent при загрузке подписки" to "User-Agent voor abonnement", "До " to "Tot ",
            "Дробит TLS-рукопожатие, помогает против DPI. Сам по себе белые списки не обходит: нужен сервер с разрешённым IP или SNI." to "Verdeelt de TLS-handshake om DPI te helpen omzeilen. Omzeilt geen allowlists op zichzelf; het server-IP of SNI moet zijn toegestaan.",
            "Идентификатор устройства. Подписка получает его в заголовке x-hwid, чтобы провайдер мог ограничивать число устройств." to "Apparaat-ID in de x-hwid-header, zodat je provider het aantal apparaten kan beperken.",
            "Скопируйте ключ или ссылку подписки и нажмите «Вставить». Сервер удаляется долгим нажатием." to "Plak een sleutel of abonnementslink met Plakken. Houd een server ingedrukt om te verwijderen."
        )
        return (if (lang == "nl") nl[s] else en[s]) ?: s
    }
    private fun text(s: String, size: Float = 15f, color: Int = tx, bold: Boolean = false) = TextView(this).apply {
        text = localized(s)
        textSize = size
        setTextColor(color)
        setTypeface(Typeface.create(th.font, if (bold) Typeface.BOLD else Typeface.NORMAL))
    }
    private fun pill(s: String, filled: Boolean = false, f: () -> Unit) =
        text(s, 14f, if (filled) ink else tx, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(14), dp(12), dp(14), dp(12))
            background = bgd(if (filled) ac else card, if (th.pillRound) 99 else 14)
            setOnClickListener { f() }
            press(this)
        }
    private fun LinearLayout.put(v: View, top: Int = 12, w: Float = 0f) =
        addView(v, LinearLayout.LayoutParams(if (w > 0) 0 else -1, -2, w).apply { topMargin = dp(top); if (w > 0) marginEnd = dp(6) })

    private fun build() {
        saveUa(); h2.removeCallbacksAndMessages(null)
        glassList.clear()
        enterAnim = shown != tab
        if (!TunnelService.connected && web != null) {
            (web!!.parent as? ViewGroup)?.removeView(web); web!!.destroy(); web = null
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) ProxyController.getInstance().clearProxyOverride({ it.run() }, {})
        }
        th = themes[prefs.getInt("accent", 0).coerceIn(themes.indices)]
        bg = prefs.getString("custom_bg", null)?.let { runCatching { Color.parseColor(it) }.getOrNull() }
            ?: Color.parseColor(th.b)
        val rawCard = Color.parseColor(th.c)
        // Glass cards are barely tinted: the frosted backdrop and the white veil do the work.
        card = if (th.glass) Color.argb(40, Color.red(rawCard), Color.green(rawCard), Color.blue(rawCard)) else rawCard
        tx = Color.parseColor(th.tx)
        dim = Color.parseColor(th.dm)
        val customAc = prefs.getString("custom_accent", null)?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        ac = customAc ?: Color.parseColor(th.a)
        ink = (if (customAc == null) th.ink else null)?.let { Color.parseColor(it) } ?: autoInk(ac)
        btnOff = ac
        btnOn = ac
        window.decorView.systemUiVisibility = 0
        val body: View = when (tab) { 0 -> page { mainPage(it) }; 1 -> morePage(); else -> page { settingsPage(it) } }
        (body.parent as? ViewGroup)?.removeView(body)
        if (shown != tab) {
            shown = tab
            body.alpha = 0f
            body.translationX = slideDir * dp(30).toFloat()
            body.animate().alpha(1f).translationX(0f).setDuration(300).setInterpolator(DecelerateInterpolator(1.6f))
        }

        val lang = prefs.getString("language", "ru") ?: "ru"
        val nav = when (lang) {
            "en" -> listOf("🛡  VPN", "✨  More", "⚙  Settings")
            "nl" -> listOf("🛡  VPN", "✨  Meer", "⚙  Instellingen")
            else -> listOf("🛡  VPN", "✨  Ещё", "⚙  Настройки")
        }
        val selColor = if (th.glass) ac else tx
        val labels = ArrayList<TextView>()
        val labelRow = LinearLayout(this)
        nav.forEachIndexed { i, n ->
            val lbl = text(n, 15f, if (tab == i) selColor else dim, tab == i).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
            }
            labels.add(lbl)
            labelRow.addView(lbl, LinearLayout.LayoutParams(0, -2, 1f))
        }
        // The glass lens that sits under the active tab and follows your finger.
        val lensView = View(this).apply {
            background = if (th.glass) {
                GlassDrawable(Color.argb(84, Color.red(ac), Color.green(ac), Color.blue(ac)), dp(24).toFloat(), false, 0,
                    resources.displayMetrics.density, true, false).also { glassList.add(it) }
            } else solid(Color.argb(40, 255, 255, 255), 24)
        }
        val bar = SlideBar(this).apply {
            setPadding(dp(6), dp(6), dp(6), dp(6))
            tabs = nav.size
            current = tab
            this.lens = lensView
            haptics = { hapticsOn() }
            onHover = { idx -> labels.forEachIndexed { j, t -> t.setTextColor(if (j == idx) selColor else dim) } }
            onSelect = { idx ->
                if (idx != tab) {
                    slideDir = if (idx > tab) 1 else -1
                    tab = idx
                    build()
                }
            }
            addView(lensView, FrameLayout.LayoutParams(0, -1))
            addView(labelRow, FrameLayout.LayoutParams(-1, -2))
            if (th.glass) {
                val barGlass = GlassDrawable(Color.argb(40, Color.red(rawCard), Color.green(rawCard), Color.blue(rawCard)),
                    dp(30).toFloat(), false, 0, resources.displayMetrics.density, false, false)
                glassList.add(barGlass)
                background = barGlass
                elevation = dp(16).toFloat()
                tag = "liquid-glass"
            } else {
                background = ColorDrawable(rawCard)
            }
        }
        // The bar floats over the content so the blur has something to blur.
        val shell = FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(body, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
                if (th.glass) setMargins(dp(14), 0, dp(14), dp(10))
            })
        }
        val frame = FrameLayout(this).apply {
            background = frameBackground()
            val activeTheme = prefs.getInt("accent", 0)
            val winter = activeTheme == 8 && prefs.getBoolean("winter_unlocked", false)
            if (th.glass) {
                addView(BlobOverlay(this@MainActivity, blobPalette(), frameBackground()) {
                    for (g in glassList) g.invalidateSelf()
                }, FrameLayout.LayoutParams(-1, -1))
            }
            if (!winter && activeTheme != 9 && th.fx) {
                val fxView: View = if (th.fxKind == "dots") ParticleOverlay(this@MainActivity, ac)
                    else FxOverlay(this@MainActivity, th.fxKind, ac)
                addView(fxView, FrameLayout.LayoutParams(-1, -1))
            }
            addView(shell, FrameLayout.LayoutParams(-1, -1))
            if (winter) addView(SnowOverlay(this@MainActivity), FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(frame)
        installLiquidGlass(frame)
    }

    private fun blend(base: Int, tint: Int, amount: Float): Int {
        val a = amount.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(base) * (1f-a) + Color.red(tint) * a).toInt(),
            (Color.green(base) * (1f-a) + Color.green(tint) * a).toInt(),
            (Color.blue(base) * (1f-a) + Color.blue(tint) * a).toInt())
    }

    /** Puts a real sampled-backdrop blur behind views tagged "liquid-glass" (the floating nav bar). */
    private fun installLiquidGlass(root: ViewGroup) {
        val decor = window.decorView as ViewGroup
        fun visit(group: ViewGroup) {
            var index = 0
            while (index < group.childCount) {
                val child = group.getChildAt(index)
                if (child is ViewGroup) visit(child)
                val shape = child.background
                if (shape is GlassDrawable && child.tag == "liquid-glass" && child !is BlurView && child.parent === group) {
                    val params = child.layoutParams
                    val wrapper = FrameLayout(this).apply {
                        clipToOutline = true
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                shape.outlineFor(view.width, view.height, outline)
                            }
                        }
                        elevation = child.elevation
                    }
                    val blur = BlurView(this).apply {
                        setupWith(decor)
                            .setFrameClearDrawable(ColorDrawable(Color.TRANSPARENT))
                            .setBlurRadius(24f)
                            .setBlurAutoUpdate(true)
                        setOverlayColor(Color.argb(34, 255, 255, 255))
                    }
                    wrapper.addView(blur, FrameLayout.LayoutParams(-1, -1))
                    child.elevation = 0f
                    group.removeViewAt(index)
                    wrapper.addView(child, FrameLayout.LayoutParams(-1, -1))
                    group.addView(wrapper, index, params)
                }
                index++
            }
        }
        visit(root)
    }

    private fun telegramPage(): View {
        fun msg(s: String) = text(s, 15f, dim).apply { gravity = Gravity.CENTER; setPadding(dp(32), dp(32), dp(32), dp(32)) }
        if (!TunnelService.connected) return msg("Подключите VPN — Telegram откроется через туннель")
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return msg("Эта версия WebView не поддерживает прокси. Обновите Android System WebView.")
        web?.let { return it }
        val w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.webViewClient = WebViewClient()
        web = w
        val proxy = ProxyConfig.Builder().addProxyRule("127.0.0.1:${TunnelService.proxyPort}").build()
        ProxyController.getInstance().setProxyOverride(proxy, { it.run() }, { w.loadUrl("https://web.telegram.org/k/") })
        return w
    }

    private fun page(f: (LinearLayout) -> Unit) = ScrollView(this).apply {
        clipToPadding = false
        isVerticalScrollBarEnabled = false
        val col = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(96)); f(this)
        }
        addView(col)
        // Cards float in one after another when you open a tab.
        if (enterAnim) {
            for (i in 0 until col.childCount) {
                val c = col.getChildAt(i)
                c.alpha = 0f
                c.translationY = dp(18).toFloat()
                c.animate().alpha(1f).translationY(0f)
                    .setStartDelay(60L + minOf(i, 14) * 28L)
                    .setDuration(340)
                    .setInterpolator(DecelerateInterpolator(1.8f))
            }
        }
    }

    private fun morePage(): View {
        val sub: View = if (more == 0) telegramPage() else pingPage()
        (sub.parent as? ViewGroup)?.removeView(sub)
        val chips = LinearLayout(this).apply { setPadding(dp(20), dp(12), dp(14), dp(8)) }
        listOf("Telegram", "Пинг").forEachIndexed { i, n -> chips.put(pill(n, more == i) { more = i; build() }, 0, 1f) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(if (more == 0) 78 else 0))
            addView(chips); addView(sub, LinearLayout.LayoutParams(-1, 0, 1f))
        }
    }

    private fun pingPage(): View {
        val on = TunnelService.connected
        val tvs = HashMap<String, TextView>()
        fun probe(n: String, host: String) = pool.execute {
            val t = System.currentTimeMillis()
            val ms = runCatching {
                val px = proxy(on)
                val c = URL("https://$host/").openConnection(px) as HttpURLConnection
                c.requestMethod = "HEAD"; c.connectTimeout = 6000; c.readTimeout = 6000; c.instanceFollowRedirects = false
                c.responseCode; c.disconnect()
                (System.currentTimeMillis() - t).toInt()
            }.getOrDefault(-1)
            runOnUiThread { svcMs[n] = ms; tvs[n]?.let { setPing(it, ms) } }
        }
        return page { col ->
            col.put(text(if (on) "Замер через VPN: реальная задержка до сайта" else "VPN выключен: замер напрямую", 13f, dim), 0)
            ipCard(col, on)
            col.put(pill("Проверить всё", true) { services.forEach { (n, u) -> tvs[n]?.text = "…"; probe(n, u) } }, 12)
            services.forEach { (n, u) ->
                val r = LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = bgd(card, 14)
                    setOnClickListener { tvs[n]?.text = "…"; probe(n, u) }
                    press(this)
                }
                val p = text("", 14f, dim, true); setPing(p, svcMs[n]); tvs[n] = p
                r.addView(text(n, 15f, tx), LinearLayout.LayoutParams(0, -2, 1f)); r.addView(p)
                col.put(r, 8)
            }
        }
    }

    private fun say(t: String) = Toast.makeText(this, localized(t), Toast.LENGTH_LONG).show()

    private fun backup(): String {
        saveUa()
        val j = JSONObject()
        prefs.all.forEach { (k, v) -> j.put((when (v) { is Int -> "i"; is Long -> "l"; is Boolean -> "b"; else -> "s" }) + ":" + k, v) }
        return j.toString()
    }

    private fun restore(text: String) {
        val j = JSONObject(text)
        val e = prefs.edit().clear()
        j.keys().forEach { key ->
            val k = key.substring(2)
            when (key[0]) {
                'i' -> e.putInt(k, j.getInt(key)); 'l' -> e.putLong(k, j.getLong(key))
                'b' -> e.putBoolean(k, j.getBoolean(key)); else -> e.putString(k, j.getString(key))
            }
        }
        e.apply()
        links = prefs.getString("links", "")!!.lines().filter { it.isNotBlank() }.toMutableList()
        subs = SubStore.load(prefs)
        selected = prefs.getInt("selected", 0); sort = prefs.getInt("sort", 0)
        build()
    }

    private fun proxy(on: Boolean) = if (on) Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", TunnelService.proxyPort)) else Proxy.NO_PROXY

    private fun ipCard(col: LinearLayout, on: Boolean) {
        val ip = text("Нажмите, чтобы узнать", 14f, dim, true)
        col.put(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = bgd(card, 14)
            addView(text("Мой IP", 15f, tx, true), LinearLayout.LayoutParams(dp(80), -2))
            addView(ip, LinearLayout.LayoutParams(0, -2, 1f))
            setOnClickListener {
                ip.text = "…"
                pool.execute {
                    val r = runCatching {
                        val c = URL("https://ipinfo.io/json").openConnection(proxy(on)) as HttpURLConnection
                        c.connectTimeout = 6000; c.readTimeout = 6000
                        val j = JSONObject(c.inputStream.bufferedReader().readText())
                        "${j.optString("ip")} · ${j.optString("city")}, ${j.optString("country")}"
                    }.getOrNull()
                    runOnUiThread { ip.text = r ?: "не удалось" }
                }
            }
            press(this)
        }, 12)
    }

    private fun setPing(tv: TextView, ms: Int?) {
        tv.text = when { ms == null -> ""; ms < 0 -> localized("нет ответа"); else -> if (prefs.getString("language", "ru") == "en") "$ms ms" else if (prefs.getString("language", "ru") == "nl") "$ms ms" else "$ms мс" }
        tv.setTextColor(Color.parseColor(when { ms == null -> return; ms in 1..149 -> "#1FA971"; ms in 150..399 -> "#F28C28"; else -> "#E5484D" }))
    }

    /** One subscription: title, traffic, expiry, and its own Refresh / Link / Delete buttons. */
    private fun subCard(col: LinearLayout, sub: SubEntry, top: Int) {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bgd(card); setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        c.addView(text(sub.title(), 16f, tx, true))
        val meta = StringBuilder("Серверов: ${sub.links.size}")
        if (sub.updated > 0L) meta.append(" · обновлено ").append(SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(sub.updated)))
        c.put(text(meta.toString(), 12f, dim), 4)
        val parts = sub.info.split("|")
        if (parts.size >= 4) {
            val used = parts[1].toLongOrNull() ?: 0L
            val total = parts[2].toLongOrNull() ?: 0L
            val exp = parts[3].toLongOrNull() ?: 0L
            if (total > 0L) {
                c.put(text("%.1f из %.1f ГБ".format(used / 1073741824.0, total / 1073741824.0), 13f, dim), 8)
                val frac = (used.toFloat() / total).coerceIn(0f, 1f)
                val bar = LinearLayout(this).apply { background = bgd(bg, 4) }
                bar.addView(View(this).apply { background = bgd(ac, 4) }, LinearLayout.LayoutParams(0, dp(6), frac))
                bar.addView(View(this), LinearLayout.LayoutParams(0, dp(6), 1f - frac))
                c.put(bar, 8)
            }
            if (exp > 0L) {
                val expired = exp * 1000 < System.currentTimeMillis()
                val label = (if (expired) "Истекла " else "До ") + SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(exp * 1000))
                c.put(text(label, 13f, if (expired) Color.parseColor("#E5484D") else dim), 8)
            }
        }
        val row = LinearLayout(this)
        row.put(pill("Обновить") { refreshSubs(listOf(sub)) }, 0, 1f)
        row.put(pill("Ссылка") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("subscription", sub.url))
            Toast.makeText(this, localized("Скопировано"), Toast.LENGTH_SHORT).show()
        }, 0, 1f)
        row.put(pill("Удалить") { confirmDeleteSub(sub) }.apply { setTextColor(Color.parseColor("#E5484D")) }, 0, 1f)
        c.put(row, 12)
        col.put(c, top)
    }

    private fun mainPage(col: LinearLayout) {
        val on = TunnelService.connected
        col.put(text("Vortex", 22f, tx, true), 0)
        // OFF: dark glass circle with an accent ring. ON: filled with the accent.
        val power = text(if (on) "Отключить" else "Подключить", 17f, if (on) ink else tx, true).apply {
            gravity = Gravity.CENTER; elevation = dp(if (th.glass) 12 else 6).toFloat()
            background = if (on) bgd(ac, 85, oval = true) else bgd(card, 85, ac, oval = true)
            if (Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = ac; outlineAmbientShadowColor = ac }
            setOnClickListener {
                note = null
                if (hapticsOn()) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                toggle()
            }
        }
        val powerStage = FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            addView(power, FrameLayout.LayoutParams(dp(170), dp(170), Gravity.CENTER))
            if (prefs.getInt("accent", 0) == 9 && prefs.getBoolean("mogg_unlocked", false)) {
                addView(OuroborosOverlay(this@MainActivity, on), FrameLayout.LayoutParams(-1, -1))
            }
        }
        col.addView(powerStage, LinearLayout.LayoutParams(dp(230), dp(230)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(16) })
        if (on) ObjectAnimator.ofPropertyValuesHolder(power, PropertyValuesHolder.ofFloat("scaleX", 1f, 1.05f), PropertyValuesHolder.ofFloat("scaleY", 1f, 1.05f))
            .apply { duration = 1300; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE }.start()
        val st = text(TunnelService.error ?: note ?: if (on) "Защищено" else "Не подключено", 15f, dim).apply { gravity = Gravity.CENTER }
        col.put(st, 20)
        if (on && TunnelService.error == null && note == null) h2.post(object : Runnable {
            override fun run() {
                val s = (System.currentTimeMillis() - TunnelService.since) / 1000
                st.text = "Защищено · %02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60); h2.postDelayed(this, 1000)
            }
        })

        if (subs.isNotEmpty()) {
            col.put(text("Подписки", 13f, dim), 24)
            subs.toList().forEachIndexed { i, s -> subCard(col, s, if (i == 0) 8 else 10) }
        }

        val row = LinearLayout(this)
        row.put(pill("Вставить") { paste() }, 0, 1f)
        row.put(pill("Обновить") { refreshSubs(subs.toList()) }, 0, 1f)
        row.put(pill("Пинг") { pingAll(false) }, 0, 1f)
        row.put(pill("Лучший", true) { pingAll(true) }, 0, 1f)
        col.put(row, 16)
        val chips = LinearLayout(this)
        listOf("Как есть", "По пингу", "По имени").forEachIndexed { i, n ->
            chips.put(pill(n, sort == i) { sort = i; prefs.edit().putInt("sort", i).apply(); build() }, 0, 1f)
        }
        col.put(chips, 8)
        pingTv.clear()
        if (links.isNotEmpty()) col.put(text("Серверы: ${links.size}", 13f, dim), 16)
        val idx = links.indices.toMutableList()
        when (sort) {
            1 -> idx.sortBy { pingMs[links[it]]?.takeIf { p -> p > 0 } ?: Int.MAX_VALUE }
            2 -> idx.sortBy { srv(links[it])?.name?.lowercase() ?: "" }
        }
        idx.forEach { i ->
            val l = links[i]
            val owner = subs.firstOrNull { l in it.links }
            val r = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(10), dp(6), dp(10))
                background = bgd(card, 14, if (i == selected) ac else 0)
                setOnClickListener { selected = i; save(); build() }
                setOnLongClickListener { confirmDeleteServer(i); true }
                press(this)
            }
            val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            names.addView(text(srv(l)?.name ?: "?", 15f, tx, i == selected))
            names.addView(text(owner?.title() ?: "Вручную", 11f, dim))
            r.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            val p = text("", 13f, dim, true); setPing(p, pingMs[l]); pingTv[l] = p; r.addView(p)
            // a real delete button, long-press still works too
            val del = text("✕", 16f, dim, true).apply {
                gravity = Gravity.CENTER; minWidth = dp(44); minHeight = dp(44)
                setOnClickListener { confirmDeleteServer(i) }
            }
            r.addView(del)
            col.put(r, 8)
        }
        if (links.isEmpty()) col.put(text("Скопируйте ключ или ссылку подписки и нажмите «Вставить». Сервер удаляется долгим нажатием.", 14f, dim), 24)
    }

    private fun bypassPackages(): MutableSet<String> =
        (prefs.getStringSet("bypass_apps", emptySet()) ?: emptySet()).toMutableSet()

    private fun chooseBypassApps() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launchIntent, 0)
            .mapNotNull { ri ->
                val ai = ri.activityInfo?.applicationInfo ?: return@mapNotNull null
                if (ai.packageName == packageName) null else ai
            }.distinctBy { it.packageName }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }
        val selectedApps = bypassPackages()
        val labels = apps.map { packageManager.getApplicationLabel(it).toString() }.toTypedArray()
        val checked = apps.map { selectedApps.contains(it.packageName) }.toBooleanArray()
        AlertDialog.Builder(this).setTitle(localized("Приложения без VPN"))
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                if (isChecked) selectedApps.add(apps[which].packageName) else selectedApps.remove(apps[which].packageName)
            }
            .setPositiveButton(localized("Сохранить")) { _, _ ->
                prefs.edit().putStringSet("bypass_apps", selectedApps).apply()
                say("Список исключений сохранён. Переподключи VPN, чтобы применить его.")
            }.setNegativeButton(localized("Отмена"), null).show()
    }

    private fun promoDialog() {
        val field = EditText(this).apply {
            hint = "Промокод"; setSingleLine(); setPadding(dp(14), dp(12), dp(14), dp(12))
            filters = arrayOf(android.text.InputFilter.LengthFilter(32))
        }
        AlertDialog.Builder(this)
            .setTitle(if (prefs.getString("language", "ru") == "en") "Activate promo code" else if (prefs.getString("language", "ru") == "nl") "Promocode activeren" else "Активация промокода")
            .setMessage("Введи промокод, чтобы открыть секретную тему.")
            .setView(field)
            .setPositiveButton(localized("Активировать")) { _, _ ->
                when (field.text.toString().trim().uppercase(Locale.ROOT)) {
                    "MOGG" -> {
                        prefs.edit().putBoolean("mogg_unlocked", true).putInt("accent", 9).apply()
                        say("WHITE SERPENT / OUROBOROS открыта")
                        build()
                    }
                    // Keep the earlier winter reward working for existing users.
                    "NEWYEAR2027" -> {
                        prefs.edit().putBoolean("winter_unlocked", true).putInt("accent", 8).apply()
                        say("Зимняя тема открыта ❄")
                        build()
                    }
                    else -> say("Такого промокода нет")
                }
            }
            .setNegativeButton(localized("Отмена"), null)
            .show()
    }

    /** Servers that belong to some other subscription than [except]. */
    private fun otherSubLinks(except: SubEntry?): Set<String> =
        subs.filter { it !== except }.flatMap { it.links }.toSet()

    /** Keeps the same server selected after the list changed, or falls back to the first one. */
    private fun reselect(selectedLink: String?) {
        selected = if (links.isEmpty()) 0 else (selectedLink?.let { links.indexOf(it) } ?: -1).let { if (it >= 0) it else 0 }
    }

    private fun confirmDeleteServer(index: Int) {
        if (index !in links.indices) return
        val link = links[index]
        val owner = subs.firstOrNull { link in it.links }
        val name = srv(link)?.name ?: "?"
        val message = if (owner != null) {
            "Сервер «$name» из подписки «${owner.title()}». Удалится только он, после обновления подписки сервер вернётся."
        } else "Удалить сервер «$name»?"
        AlertDialog.Builder(this)
            .setTitle("Удаление сервера")
            .setMessage(message)
            .setNegativeButton(localized("Отмена"), null)
            .setPositiveButton("Удалить") { _, _ -> deleteServer(index) }
            .show()
    }

    private fun deleteServer(index: Int) {
        if (index !in links.indices) return
        val link = links[index]
        val selectedLink = links.getOrNull(selected)
        links.removeAt(index)
        subs.forEach { it.links.remove(link) }
        reselect(selectedLink)
        if (selectedLink == link && TunnelService.connected) startService(Intent(this, TunnelService::class.java))
        saveSubs(); save()
        note = "Сервер удалён"
        build()
    }

    private fun confirmDeleteSub(sub: SubEntry) {
        AlertDialog.Builder(this)
            .setTitle("Удалить подписку?")
            .setMessage("«${sub.title()}»: будут удалены ссылка подписки и её серверы (${sub.links.size}). Серверы, добавленные вручную, останутся.")
            .setNegativeButton(localized("Отмена"), null)
            .setPositiveButton("Удалить") { _, _ -> deleteSub(sub) }
            .show()
    }

    private fun deleteSub(sub: SubEntry) {
        val selectedLink = links.getOrNull(selected)
        val keep = otherSubLinks(sub)
        val gone = sub.links.filter { it !in keep }.toSet()
        links.removeAll { it in gone }
        subs.remove(sub)
        reselect(selectedLink)
        if (selectedLink != null && selectedLink in gone && TunnelService.connected) startService(Intent(this, TunnelService::class.java))
        saveSubs(); save()
        note = "Подписка удалена"
        build()
    }

    /** Puts a freshly downloaded subscription into the server list. Returns the server count, or -1 if it is empty. */
    private fun applyFetched(sub: SubEntry, r: Sub): Int {
        val plain = if ("://" in r.body) r.body else runCatching { decode64(r.body) }.getOrDefault("")
        val found = plain.lines().map { it.trim() }.filter { parseLink(it) != null }.distinct()
        if (found.isEmpty()) return -1
        val selectedLink = links.getOrNull(selected)
        val keep = otherSubLinks(sub)
        val old = sub.links.toSet()
        // drop what this subscription used to have, unless it is still there or another subscription has it
        links.removeAll { it in old && it !in keep && it !in found }
        for (l in found) if (l !in links) links.add(l)
        sub.links = found.toMutableList()
        sub.info = r.info
        sub.updated = System.currentTimeMillis()
        reselect(selectedLink)
        return found.size
    }

    private fun refreshSubs(targets: List<SubEntry>, silent: Boolean = false) {
        if (targets.isEmpty()) {
            if (!silent) { note = "Сначала вставьте ссылку подписки"; build() }
            return
        }
        if (!silent) { note = "Загружаю подписку…"; build() }
        val hw = if (prefs.getBoolean("hwid", true)) hwid() else null
        val ua = prefs.getString("ua", "Vortex/1.0")!!
        thread {
            val results = targets.map { s -> s to runCatching { fetchSub(s.url, ua, hw) }.getOrNull() }
            runOnUiThread {
                var ok = 0
                var fail = 0
                var servers = 0
                for ((s, r) in results) {
                    val count = if (r == null) -1 else applyFetched(s, r)
                    if (count < 0) {
                        fail++
                        // a subscription that never loaded is not worth keeping
                        if (s.updated == 0L && s.links.isEmpty()) subs.remove(s)
                    } else {
                        ok++
                        servers += count
                    }
                }
                saveSubs(); save()
                if (!silent || fail > 0) {
                    note = when {
                        ok == 0 -> "Не удалось загрузить подписку"
                        fail > 0 -> "Обновлено подписок: $ok, с ошибкой: $fail"
                        else -> "Обновлено подписок: $ok · серверов: $servers"
                    }
                }
                build()
            }
        }
    }

    private fun addSubscription(url: String) {
        val existing = subs.firstOrNull { it.url == url }
        val sub = existing ?: SubEntry(SubStore.newId(), url, "", mutableListOf(), 0L).also { subs.add(it); saveSubs() }
        refreshSubs(listOf(sub))
    }

    private fun colorDialog(title: String, key: String, fallback: String) {
        val field = EditText(this).apply {
            setSingleLine(); hint = "#RRGGBB"; setText(prefs.getString(key, fallback))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        AlertDialog.Builder(this).setTitle(title).setView(field)
            .setPositiveButton(localized("Сохранить")) { _, _ ->
                val value = field.text.toString().trim()
                val valid = runCatching { Color.parseColor(value); true }.getOrDefault(false)
                if (valid) { prefs.edit().putString(key, value).apply(); build() }
                else say("Укажи цвет в формате #RRGGBB")
            }
            .setNeutralButton("Сбросить") { _, _ -> prefs.edit().remove(key).apply(); build() }
            .setNegativeButton(localized("Отмена"), null).show()
    }

    private fun settingsPage(col: LinearLayout) {
        col.put(text("Настройки", 22f, tx, true), 0)
        col.put(text("Оформление", 16f, tx, true), 24)
        col.put(text("Готовые темы", 13f, dim), 4)
        themes.forEachIndexed { i, t ->
            if ((i != 8 || prefs.getBoolean("winter_unlocked", false)) &&
                (i != 9 || prefs.getBoolean("mogg_unlocked", false))) {
                val row = LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = bgd(card, 16, if (prefs.getInt("accent", 0) == i) ac else Color.argb(45, 255, 255, 255))
                    setOnClickListener { prefs.edit().putInt("accent", i).apply(); build() }
                    press(this)
                }
                row.addView(View(this).apply { background = bgd(Color.parseColor(t.a), oval = true) }, LinearLayout.LayoutParams(dp(28), dp(28)))
                row.addView(text(t.n, 15f, tx, true), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
                if (prefs.getInt("accent", 0) == i) row.addView(text("✓", 18f, ac, true))
                col.put(row, 8)
            }
        }
        if (!prefs.getBoolean("winter_unlocked", false) || !prefs.getBoolean("mogg_unlocked", false)) {
            col.put(pill("Ввести промокод") { promoDialog() }, 10)
        }
        if (prefs.getBoolean("winter_unlocked", false)) col.put(text("❄ Зимняя тема открыта", 13f, dim), 8)
        if (prefs.getBoolean("mogg_unlocked", false)) col.put(text("🐍 WHITE SERPENT / OUROBOROS открыта", 13f, dim), 8)
        col.put(text("Цвета интерфейса", 16f, tx, true), 24)
        val colorRow = LinearLayout(this)
        colorRow.put(pill("Цвет фона") { colorDialog("Цвет фона", "custom_bg", themes[prefs.getInt("accent", 0).coerceIn(themes.indices)].b) }, 0, 1f)
        colorRow.put(pill("Цвет акцента") { colorDialog("Цвет акцента", "custom_accent", themes[prefs.getInt("accent", 0).coerceIn(themes.indices)].a) }, 0, 1f)
        col.put(colorRow, 8)
        col.put(text("Отклик", 16f, tx, true), 24)
        col.put(toggle("Виброотклик", "haptics", true), 8)
        col.put(text("Язык", 16f, tx, true), 24)
        val langs = listOf("Русский" to "ru", "English" to "en", "Nederlands" to "nl")
        val langRow = LinearLayout(this)
        langs.forEach { (label, code) ->
            langRow.put(pill(label, prefs.getString("language", "ru") == code) {
                prefs.edit().putString("language", code).apply()
                say(if (code == "ru") "Язык выбран: русский" else if (code == "en") "Language selected: English" else "Taal gekozen: Nederlands")
                build()
            }, 0, 1f)
        }
        col.put(langRow, 8)
        col.put(text("Подключение", 16f, tx, true), 24)
        col.put(pill("Приложения без VPN") { chooseBypassApps() }, 8)
        val bypassCount = bypassPackages().size
        val bypassSummary = when (prefs.getString("language", "ru")) {
            "en" -> "Apps bypassed: $bypassCount. These apps use a direct connection; all others use VPN."
            "nl" -> "Apps buiten VPN: $bypassCount. Deze apps verbinden rechtstreeks; de rest gebruikt VPN."
            else -> "Исключено приложений: $bypassCount. Они будут работать напрямую, остальные — через VPN."
        }
        col.put(text(bypassSummary, 13f, dim), 4)
        col.put(text("Подписки", 16f, tx, true), 24)
        col.put(toggle("Автообновление при запуске", "autosub", false), 8)
        col.put(text("При запуске приложения серверы всех подписок обновляются сами. Серверы, добавленные вручную, не трогаются.", 13f, dim), 4)
        col.put(text("Белые списки", 16f, tx, true), 24)
        col.put(text("Дробит TLS-рукопожатие, помогает против DPI. Сам по себе белые списки не обходит: нужен сервер с разрешённым IP или SNI.", 13f, dim), 4)
        col.put(toggle("Фрагментация TLS", "frag", false), 8)
        col.put(text("Обновление", 16f, tx, true), 24)
        val buildInfo = when (prefs.getString("language", "ru")) {
            "en" -> "Build #${BuildConfig.VERSION_CODE}. Updates install over the current app; no need to uninstall."
            "nl" -> "Build #${BuildConfig.VERSION_CODE}. Updates installeren over de huidige app; verwijderen is niet nodig."
            else -> "Сборка #${BuildConfig.VERSION_CODE}. Обновления ставятся поверх, удалять приложение не нужно."
        }
        col.put(text(buildInfo, 13f, dim), 4)
        col.put(pill("Проверить обновления") { checkUpdate(true) }, 8)
        col.put(text("Данные", 16f, tx, true), 24)
        val dataInfo = when (prefs.getString("language", "ru")) {
            "en" -> "Servers and settings are kept when updating. Export a backup before uninstalling the app."
            "nl" -> "Servers en instellingen blijven behouden bij updates. Maak een back-up voordat je de app verwijdert."
            else -> "Серверы и настройки сохраняются при обновлении. Сделай копию файла на случай удаления приложения."
        }
        col.put(text(dataInfo, 13f, dim), 4)
        val bk = LinearLayout(this)
        bk.put(pill("Сохранить в файл") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "vortex-backup.json"), 2)
        }, 0, 1f)
        bk.put(pill("Восстановить") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 3)
        }, 0, 1f)
        col.put(bk, 8)
        col.put(text("HWID", 16f, tx, true), 24)
        col.put(text("Идентификатор устройства. Подписка получает его в заголовке x-hwid, чтобы провайдер мог ограничивать число устройств.", 13f, dim), 4)
        col.put(toggle("Отправлять HWID", "hwid", true), 8)
        col.put(text(hwid(), 14f, tx), 8)
        col.put(pill("Скопировать HWID") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("hwid", hwid()))
            Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show()
        }, 8)
        col.put(text("User-Agent при загрузке подписки", 16f, tx, true), 24)
        uaField = EditText(this).apply {
            setText(prefs.getString("ua", "Vortex/1.0")); setTextColor(tx); setSingleLine()
            background = bgd(card, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        col.put(uaField!!, 8)
    }

    private fun toggle(label: String, key: String, def: Boolean) = Switch(this).apply {
        text = localized(label); setTextColor(tx); isChecked = prefs.getBoolean(key, def)
        setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(key, v).apply()
            if (key == "amoled") build()
            // let the user feel what they just switched on
            if (key == "haptics" && v) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun paste() {
        val t = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: return
        if (t.startsWith("https://") || t.startsWith("http://")) addSubscription(t) else addLinks(t)
    }

    private fun addLinks(text: String) {
        val plain = if ("://" in text) text else runCatching { decode64(text) }.getOrDefault("")
        val found = plain.lines().map { it.trim() }.filter { parseLink(it) != null && it !in links }
        links.addAll(found); save(); note = "Добавлено серверов: ${found.size}"; build()
    }

    private fun pingAll(pick: Boolean) {
        if (links.isEmpty()) return
        if (pick) { note = "Ищу лучший сервер…"; build() }
        left.set(links.size)
        links.toList().forEach { link ->
            pool.execute {
                val s = srv(link)
                val ms = if (s == null) -1 else runCatching {
                    val t = System.currentTimeMillis()
                    Socket().use { it.connect(InetSocketAddress(s.host, s.port), 3000) }
                    (System.currentTimeMillis() - t).toInt().coerceAtLeast(1)
                }.getOrDefault(-1)
                runOnUiThread {
                    pingMs[link] = ms; pingTv[link]?.let { setPing(it, ms) }
                    if (left.decrementAndGet() == 0) pingDone(pick)
                }
            }
        }
    }

    private fun pingDone(pick: Boolean) {
        if (!pick) { if (sort == 1) build(); return }
        val best = links.indices.filter { (pingMs[links[it]] ?: -1) > 0 }.minByOrNull { pingMs[links[it]]!! }
        if (best == null) { note = "Ни один сервер не отвечает. Возможно, включены белые списки: нужен сервер с разрешённым IP/SNI"; build(); return }
        selected = best; save(); note = "Лучший: ${srv(links[best])?.name}"
        val ask = VpnService.prepare(this)
        if (ask != null) startActivityForResult(ask, 1) else connect()
        build()
    }

    private fun toggle() {
        if (TunnelService.connected) { startService(Intent(this, TunnelService::class.java)); return }
        if (selected !in links.indices) { note = "Сначала добавьте и выберите сервер"; build(); return }
        val ask = VpnService.prepare(this)
        if (ask != null) startActivityForResult(ask, 1) else connect()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        val uri = data?.data
        when (request) {
            1 -> connect()
            2 -> uri?.let { u ->
                val ok = runCatching { contentResolver.openOutputStream(u)!!.use { it.write(backup().toByteArray()) } }.isSuccess
                say(if (ok) "Резервная копия сохранена" else "Не удалось сохранить")
            }
            3 -> uri?.let { u ->
                val ok = runCatching { restore(contentResolver.openInputStream(u)!!.bufferedReader().readText()) }.isSuccess
                say(if (ok) "Данные восстановлены" else "Файл не подходит")
            }
        }
    }

    private fun connect() {
        val i = Intent(this, TunnelService::class.java).putExtra("link", links[selected]).putExtra("frag", prefs.getBoolean("frag", false))
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }
}

/**
 * @param glass  true = liquid-glass surfaces, false = flat surfaces (only DotiFy)
 * @param rs     corner radius scale for cards/buttons
 * @param pillRound  fully rounded (capsule) buttons, like Spotify
 * @param ink    text colour on accent-filled controls (null = picked automatically)
 * @param fx     background particles on/off
 * @param fxKind particle look: dots, embers, petals, rain, stars, fireflies, bubbles
 * @param tint   how strongly the accent tints the top of the screen
 * @param grad   optional gradient used for accent-filled controls (Instagram)
 */
class Th(
    val n: String, val a: String, val b: String, val c: String,
    val glass: Boolean = true,
    val rs: Float = 1.2f,
    val pillRound: Boolean = false,
    val tx: String = "#F2F4F8",
    val dm: String = "#929AAA",
    val ink: String? = null,
    val font: String = "sans-serif",
    val fx: Boolean = true,
    val fxKind: String = "dots",
    val tint: Float = 0f,
    val grad: List<String>? = null
)


private class ParticleOverlay(context: android.content.Context, accent: Int) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = accent
        alpha = 54
        style = android.graphics.Paint.Style.FILL
    }
    private val particles = Array(30) { i ->
        floatArrayOf(((i * 97) % 991) / 991f, ((i * 173) % 983) / 983f,
            1.1f + (i % 3) * 0.65f, 0.012f + (i % 5) * 0.004f,
            ((i % 7) - 3) * 0.002f)
    }
    private var lastFrame = 0L
    private val choreographer by lazy { android.view.Choreographer.getInstance() }
    private val callback = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            val dt = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, .05f)
            lastFrame = frameTimeNanos
            particles.forEach { p ->
                p[1] -= p[3] * dt
                p[0] += p[4] * dt
                if (p[1] < -.02f) { p[1] = 1.02f; p[0] = (p[0] * 997f + 137f) % 1f }
                if (p[0] < -.02f) p[0] = 1.02f
                if (p[0] > 1.02f) p[0] = -.02f
            }
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        particles.forEach { p -> canvas.drawCircle(p[0] * width, p[1] * height, p[2], paint) }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); isClickable = false; isFocusable = false; choreographer.postFrameCallback(callback) }
    override fun onDetachedFromWindow() { choreographer.removeFrameCallback(callback); lastFrame = 0L; super.onDetachedFromWindow() }
}

private class SnowOverlay(context: android.content.Context) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        alpha = 190
        style = android.graphics.Paint.Style.FILL
    }
    // x, y, radius, vertical speed, horizontal drift (normalized coordinates / second)
    private val flakes = Array(42) { i ->
        floatArrayOf(
            ((i * 73) % 997) / 997f,
            ((i * 137) % 991) / 991f,
            1.3f + (i % 4) * 0.55f,
            0.13f + (i % 5) * 0.035f,
            0.008f + (i % 3) * 0.003f
        )
    }
    private var lastFrameNanos = 0L
    private val choreographer by lazy { android.view.Choreographer.getInstance() }
    private val frameCallback = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            val dt = if (lastFrameNanos == 0L) 0f else
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastFrameNanos = frameTimeNanos
            for (flake in flakes) {
                flake[1] += flake[3] * dt
                flake[0] += flake[4] * dt
                if (flake[1] > 1.02f) {
                    flake[1] = -0.02f
                    flake[0] = ((flake[0] * 997f + 137f) % 997f) / 997f
                }
                if (flake[0] > 1.02f) flake[0] = -0.02f
            }
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        for (flake in flakes) canvas.drawCircle(flake[0] * w, flake[1] * h, flake[2], paint)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isClickable = false
        isFocusable = false
        lastFrameNanos = 0L
        choreographer.postFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        choreographer.removeFrameCallback(frameCallback)
        lastFrameNanos = 0L
        super.onDetachedFromWindow()
    }
}
