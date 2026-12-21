package cn.widgetisland.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.text.Editable
import android.util.Base64
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {
    internal fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    // 外观：跟随系统/浅色/深色（pref appearance=auto|light|dark）
    // 颜色 getter 每页被调用上百次，缓存结果，showTab 时刷新
    internal var darkCache: Boolean? = null
    internal fun isDark(): Boolean = darkCache ?: when (
        prefs(this).getString("appearance", "auto")) {
        "dark" -> true; "light" -> false
        else -> (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }.also { darkCache = it }
    // 信息层级三档：ink 标题/数值 > gray 说明 > faint 次要/占位，字号字重再拉开
    internal val ink: Int get() = if (isDark()) 0xFFF5F5F7.toInt() else 0xFF16232E.toInt()
    internal val gray: Int get() = if (isDark()) 0xFFB0B0B6.toInt() else 0xFF5A6B7A.toInt()
    internal val faint: Int get() = if (isDark()) 0xFF8E8E93.toInt() else 0xFF93A3B1.toInt()
    internal val paper: Int get() = if (isDark()) 0xFF161617.toInt() else 0xFFEEF3F7.toInt()
    internal val cardBg: Int get() = if (isDark()) 0xFF2C2C2E.toInt() else 0xFFFFFFFF.toInt()
    internal val hairline: Int get() = if (isDark()) 0xFF4A4A4E.toInt() else 0xFFD9E1EA.toInt()
    internal val softFill: Int get() = if (isDark()) 0xFF3F3F42.toInt() else 0xFFE8EEF4.toInt()
    // 输入框：深色下与卡片拉开（更深底+更亮描边），浅色下白底描边，不再融进卡片
    internal val inputFill: Int get() = if (isDark()) 0xFF1C1C1E.toInt() else 0xFFFAFAFC.toInt()
    internal val inputStroke: Int get() = if (isDark()) 0xFF5C5C61.toInt() else 0xFFCBD6E2.toInt()
    internal val macBlue = Color.parseColor("#0071E3")
    internal var tab = 0
    internal var query = ""
    internal var cat = "全部"
    internal lateinit var content: FrameLayout
    internal lateinit var navBar: LinearLayout
    // 真毛玻璃底栏：navWrap 垫模糊采样层，navBar 只剩色罩
    internal lateinit var navWrap: FrameLayout
    internal lateinit var navBackdrop: ImageView
    internal lateinit var navBackdropNext: ImageView // 切页交叉淡入第二层
    internal var backdropBusy = false; internal var navReady = false
    internal var backdropTransitioning = false; internal var backdropToken = 0
    internal var lastBackdropAt = 0L; internal var backdropGen = 0 // 采样代次
    // 底栏左右滑动切页的手势状态
    internal var navTouchX = 0f; internal var navTouchY = 0f
    internal var navTouching = false; internal var navSwiped = false
    // 底栏图标块列表、放大拖选状态（文字常驻，不再用名称浮签）
    internal val navTiles = mutableListOf<View>()
    // 选中药丸独立浮层（拖选跟手）+ 胶囊下方渐隐底衬，见 UiBits
    internal lateinit var navPill: View; internal lateinit var navFade: View
    internal lateinit var navWave: NavWaveView // 胶囊底部 9dp 波浪带（文字之下）
    internal lateinit var navGlass: View // 玻璃罩（药丸在其上、图标之下）
    internal var navPillAnimating = false
    internal fun navPillReady() = ::navPill.isInitialized
    internal fun navGlassReady() = ::navGlass.isInitialized
    internal fun navWaveReady() = ::navWave.isInitialized
    internal val navIcons = mutableListOf<LineIconView>()
    internal val navLabels = mutableListOf<TextView>()
    internal var navDownAt = 0L; internal var navScrubbing = false
    internal var navHover = -1; internal var navPrevTab = -1
    internal var navBarScreenLeft = 0
    // 页面区横滑跟手状态（PageDrag）：当前页+相邻页实时位移松手吸附
    internal var pageTouchX = 0f; internal var pageTouchY = 0f; internal var pageDragDx = 0f
    internal var pageCandidate = false; internal var pageDragging = false; internal var pageSettling = false
    internal var pageNeighbor: View? = null; internal var pageNeighborTab = -1; internal var pageBackdropToken = 0
    internal var pageSettleCommit = false; internal var navSyncNearest = -1
    // 底栏当前连续进度（药丸/波浪/放大/选中色的唯一真源）
    internal var navProgress = 0f; internal var navHoldProgress = false
    internal var navColorCacheKey = 0L; internal var navColorCache = IntArray(3)
    internal var navTintCache = IntArray(4) { Int.MIN_VALUE }; internal var navLabelCache = IntArray(4) { Int.MIN_VALUE }
    internal var pageNavSyncPending = false; internal var pageNavSyncGen = 0
    internal var pageNavSyncProgress = 0f; internal var pageNavSyncAmp = 0f; internal val pageCache = mutableMapOf<Int, View>(); internal var pagePrebuild: Runnable? = null
    internal var pageVelocity: android.view.VelocityTracker? = null; internal var pageAnimator: android.animation.ValueAnimator? = null
    internal val backdropHandler = Handler(android.os.Looper.getMainLooper())
    internal var backdropPending: Runnable? = null
    internal var gridBox: LinearLayout? = null
    internal val scrollPos = mutableMapOf<Int, Int>()
    internal var afterPick: (() -> Unit)? = null
    internal var afterPickBg: (() -> Unit)? = null
    internal var pickBgInstance: Int = -1
    internal var paletteCandidate: Int = 0
    internal var themeAdvancedExpanded = false
    // 配置页快照回滚：进页时存实例设置，取消/返回恢复
    internal var configSnapshotWid: Int = -1
    internal var configSnapshot: Map<String, Any?>? = null
    internal var configEditMode: Boolean = false
    // 详情弹窗滚动保留：chip 重建不回顶
    internal val detailScrollY = mutableMapOf<String, Int>()
    // 底栏点按统一动画：页面/药丸/波浪/虚化共用一个 progress
    internal var navProgressAnimator: android.animation.ValueAnimator? = null
    internal var backdropNextReady: Boolean = false
    internal val searchHandler = Handler(android.os.Looper.getMainLooper())
    internal val searchRunnable = Runnable { fillGrid() }

    data class W(val id: String, val name: String, val desc: String,
                 val cat: String, val size: String, val cls: Class<*>,
                 val c1: String, val c2: String)

    internal val widgets = listOf(
        W("clock", "时钟", "大字时间+日期问候", "时间", "2×2", ClockWidget::class.java, "#2B2D6E", "#0071E3"),
        W("calendar", "月历", "整月日历，今天高亮", "时间", "4×4", CalendarWidget::class.java, "#FF9E5B", "#FF6B8A"),
        W("battery", "电量", "电量与充电状态", "生活", "2×2", BatteryWidget::class.java, "#0E5E4A", "#7BE495"),
        W("weather", "天气", "选城市看天气", "生活", "2×2", WeatherWidget::class.java, "#1D6FE0", "#8FE3FF"),
        W("music", "音乐", "系统播放控制（可选授权）", "娱乐", "4×2", MusicWidget::class.java, "#2A1230", "#C73E7A"),
        W("todo", "待办", "你的今日清单", "效率", "2×2", TodoWidget::class.java, "#FFB35C", "#FF7A59"),
        W("pomo", "番茄钟", "25 分钟专注计时", "效率", "2×2", PomodoroWidget::class.java, "#8F1D2C", "#FF8A5B"),
        W("count", "倒数日", "距重要日子几天", "时间", "2×2", CountdownWidget::class.java, "#7A1E5E", "#FF9E5B"),
        W("love", "恋爱纪念日", "在一起天数+周年倒数", "生活", "2×2", LoveWidget::class.java, "#8E1E4F", "#FF9EBB"),
        W("photo", "照片相框", "多张我的照片轮换", "娱乐", "2×2", PhotoWidget::class.java, "#5B8DEF", "#B388FF"),
        W("counter", "计数器", "点按加减计数", "效率", "2×2", CounterWidget::class.java, "#065A60", "#5EEAD4"),
        W("steps", "步数", "今日步数（需授权）", "健康", "2×2", StepsWidget::class.java, "#14532D", "#A7F3C9"),
        W("note", "便签", "随手记一句话", "效率", "2×2", NoteWidget::class.java, "#E8B93D", "#FFE98A"),
        W("habit", "习惯打卡", "连续天数，点按打卡", "健康", "2×2", HabitWidget::class.java, "#0B5563", "#7BE4B0"),
        W("quote", "每日一句", "48句分类，点按换一句", "生活", "4×2", QuoteWidget::class.java, "#3D2C6E", "#E8B4D8"),
        W("analog", "表盘时钟", "指针表盘+日期 · 每秒更新", "时间", "2×2", AnalogWidget::class.java, "#1F2A5A", "#8FE3FF"),
        W("water", "喝水提醒", "每天8杯，点按记录", "健康", "2×2", WaterWidget::class.java, "#065A8A", "#7DD3FC"),
        W("work", "下班倒计时", "距18:00还有多久", "效率", "2×2", WorkWidget::class.java, "#4A2C6D", "#F0ABFC"),
        W("decision", "决策转盘", "转一转，吃什么喝什么", "娱乐", "2×2", DecisionWidget::class.java, "#8A3B12", "#FDE68A"),
        W("lottery", "今日运势", "每日一签带宜忌", "娱乐", "2×2", LotteryWidget::class.java, "#6D1230", "#F9A8D4"),
        W("earphone", "耳机岛", "耳机连接+手机电量", "美化", "2×1", EarphoneWidget::class.java, "#102A43", "#A7F3D0"),
        W("pet", "鲸鱼宠物", "小蓝鲸陪你喝水走路专注", "娱乐", "2×2", PetWidget::class.java, "#1D6FE0", "#8FE3FF"),
        W("badge", "工牌", "姓名部门，能打卡换状态", "美化", "2×2", BadgeWidget::class.java, "#0F3B4D", "#A7F3D0"),
        W("salary", "发薪倒数", "每月发薪日倒数", "效率", "2×1", SalaryWidget::class.java, "#14532D", "#FDE68A"),
        W("ocean", "海洋组件", "6个场景带月相", "美化", "2×2", OceanWidget::class.java, "#062A5E", "#7DD3FC"),
        W("sticker", "贴纸", "三包36张点按换", "美化", "1×1", StickerWidget::class.java, "#8A3B12", "#FFE98A"))

    internal val styles = listOf(
        "white" to "白卡", "gradient" to "渐变",
        "pastel" to "粉彩", "dark" to "暗色")
    internal val cats = listOf("全部", "收藏", "时间", "生活", "效率", "健康", "娱乐", "美化")
    internal fun style() = widgetStyle(this)
    internal fun favs(): MutableSet<String> =
        (prefs(this).getStringSet("favs", emptySet()) ?: emptySet())
            .filter { id -> widgets.any { it.id == id } }.toMutableSet()
    internal fun desk(): MutableList<String> =
        // 默认搭配与随机同一口径：2 半宽 + 1 宽，整组落在手机框内
        (prefs(this).getString("desk_widgets", "clock,weather,music") ?: "")
            .split(",").filter { id -> widgets.any { it.id == id } }.toMutableList()

    // ---------- 规格（在各功能组件里选大小） ----------
    internal val sizeSpecs = listOf("1×2", "2×1", "2×2", "4×2", "4×4")
    internal fun specOptions(w: W): List<String> =
        // 鲸鱼宠物、决策转盘只做 2×2 一种尺寸，不给其他规格
        if (w.id == "pet" || w.id == "decision") listOf("2×2")
        else (listOf(w.size) + sizeSpecs).distinct().filter { it !in (BANNED_SPECS[w.id] ?: emptySet()) }
    /** 默认规格；旧存的被砍规格回落默认，不再按小规格预览/添加。 */
    internal fun defaultSpec(w: W): String =
        if (w.id == "pet") "2×2"
        else (prefs(this).getString("size_${w.id}", w.size) ?: w.size).takeIf { it in specOptions(w) } ?: w.size
    internal fun instanceSpec(w: W, wid: Int): String =
        if (w.id == "pet") "2×2"
        else withWidgetInstance(wid) { prefs(this).getString("widget_size", "") ?: "" }
            .takeIf { it in specOptions(w) } ?: defaultSpec(w)
    // 详情预览一格 80dp 时的占格高（行×80），与 preview 按格定尺寸一致
    internal fun specPreviewHeight(spec: String): Int =
        specRows(spec) * 80
    internal fun sizeChips(w: W, current: String, onPick: (String) -> Unit): View {
        val r = row()
        specOptions(w).forEach { spec ->
            r.addView(chip(spec, current == spec) { onPick(spec) }) }
        return hScroll(r)
    }

    internal fun loadBitmap(file: java.io.File): Bitmap? = try {
        // 采样解码（最大边 1024），原图全尺寸解码是相框/预览 OOM 闪退主因
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1024 ||
                bounds.outHeight / (sample * 2) >= 1024) sample *= 2
            BitmapFactory.decodeFile(file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } catch (e: Throwable) { CrashGuard.log(this, "loadBitmap", e); null }
    // 缩略图缓存：大图全尺寸解码一张约 8MB
    // 主线程 setImageResource 是卡顿/OOM 主因。改采样解码+LRU缓存+后台线程。
    internal val thumbCache = object : android.util.LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtLeast(8192)) {
        override fun sizeOf(k: String, v: Bitmap) = v.byteCount / 1024 }
    // 图片解码共享线程池：旧版每张缩略图新建 Thread
    internal val imgPool = java.util.concurrent.Executors.newFixedThreadPool(3)
    internal fun loadThumb(resId: Int, maxEdge: Int): Bitmap? {
        val key = "$resId@$maxEdge"
        thumbCache.get(key)?.let { return it }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, resId, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxEdge ||
                bounds.outHeight / (sample * 2) >= maxEdge) sample *= 2
            // 小图用 RGB_565（内存减半，缩略图无可见色带）；大图预览保 ARGB
            val raw = BitmapFactory.decodeResource(resources, resId,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    if (maxEdge <= 560)
                        inPreferredConfig = Bitmap.Config.RGB_565 })
            // 采样是 2 的幂次，常解出比需要的还大一倍，再精确缩到 maxEdge 宽
            val bmp = if (raw != null && raw.width > maxEdge) {
                val h = (raw.height.toFloat() * maxEdge / raw.width).toInt()
                    .coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, maxEdge, h, true)
                    .also { if (it !== raw) raw.recycle() }
            } else raw
            bmp?.also { thumbCache.put(key, it) }
        } catch (e: Throwable) { CrashGuard.log(this, "loadThumb", e); null }
    }
    internal fun ImageView.setThumb(resId: Int, maxEdge: Int = 540) {
        setBackgroundColor(softFill)
        tag = resId
        loadThumbCachedOnly(resId, maxEdge)?.let { setImageBitmap(it); return }
        alpha = 0.35f
        imgPool.execute {
            val bmp = loadThumb(resId, maxEdge)
            if (bmp != null) post { if (tag == resId) { setImageBitmap(bmp); animate().alpha(1f).setDuration(420).setInterpolator(PathInterpolator(0.22f,1f,0.36f,1f)).start() } }
        }
    }
    /** 自选图异步缩略图（旧版主线程 loadBitmap，选大图进页面就卡）。 */
    internal fun ImageView.setFileThumb(file: java.io.File, maxEdge: Int = 540) {
        setBackgroundColor(softFill)
        val key = "file:${file.absolutePath}@${file.lastModified()}@$maxEdge"
        tag = key
        thumbCache.get(key)?.let { setImageBitmap(it); return }
        alpha = 0.35f
        imgPool.execute {
            val bmp = try {
                val bounds = BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxEdge ||
                    bounds.outHeight / (sample * 2) >= maxEdge) sample *= 2
                BitmapFactory.decodeFile(file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565 })
            } catch (e: Throwable) {
                CrashGuard.log(this@MainActivity, "fileThumb", e); null }
            if (bmp != null) {
                thumbCache.put(key, bmp)
                post { if (tag == key) { setImageBitmap(bmp); animate().alpha(1f).setDuration(420).setInterpolator(PathInterpolator(0.22f,1f,0.36f,1f)).start() } }
            }
        }
    }
    internal fun loadThumbCachedOnly(resId: Int, maxEdge: Int): Bitmap? =
        thumbCache.get("$resId@$maxEdge")
    internal fun rounded(view: View, r: Int) = rounded(view, r.toFloat())
    internal fun grad(c1: String, c2: String, r: Int, stroke: Int = 0): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(c1), Color.parseColor(c2))).apply {
            cornerRadius = dp(r).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke) }
    internal fun solid(color: Int, r: Int, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(r).toFloat(); setColor(color)
            if (stroke != 0) setStroke(dp(1), stroke) }
    internal fun label(text: String, size: Float, color: Int = ink, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color); setBackgroundColor(Color.TRANSPARENT) // 防白矩形
            typeface = widgetTypeface(this@MainActivity, bold)
            includeFontPadding = false
            ellipsize = android.text.TextUtils.TruncateAt.END
            // 中文不按词断行，防竖排
            if (Build.VERSION.SDK_INT >= 23) {
                breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            }
            letterSpacing = if (size >= 28f) -0.035f else if (size >= 20f) -0.025f else if (size >= 15f) -0.012f else 0.002f
        }
    internal fun col(pad: Int = 20) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.TRANSPARENT)
        // 底部留白；胶囊避让由 showTab 给 ScrollView 加
        setPadding(dp(pad), dp(18), dp(pad), dp(28)) }
    /** 输入框底：液态玻璃次级填充，深浅色都和所在卡片分得开。 */
    internal fun inputBg(r: Int = 14) = liquidSoft(r, bands = false)
    internal fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.TRANSPARENT) }
    internal fun press(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.action) {
                // 液态形变：按下横向微胀、纵向压扁，像按一滴液体
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(1.015f).scaleY(0.955f)
                    .alpha(0.94f).setDuration(110)
                    .setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    // 松手过冲回弹（液态表面张力感），再落回原形
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420)
                        .setInterpolator(android.view.animation.OvershootInterpolator(2.2f)).start()
            }
            false
        }
    }
    internal fun enter(v: View, delay: Long = 0) {
        v.alpha = 0f; v.translationY = dp(16).toFloat(); v.scaleX = 0.985f; v.scaleY = 0.985f
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(delay)
            .setDuration(620).setInterpolator(PathInterpolator(0.22f, 1f, 0.36f, 1f)).start()
    }
    internal fun section(text: String, sub: String? = null): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(2), dp(32), dp(2), dp(14))
            addView(label(text, 21f, ink, true).apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 16f) })
            if (sub != null) addView(label(sub, 13f, gray).apply {
                setLineSpacing(0f, 1.45f); setPadding(0, dp(6), 0, 0) })
        }
    internal fun chip(text: String, selected: Boolean, onClick: () -> Unit): TextView =
        label(text, 13f, if (selected) Color.WHITE else ink, selected).apply {
            gravity = Gravity.CENTER
            setPadding(dp(15), dp(9), dp(15), dp(9))
            fitSingleLine(this, 11f)
            background = if (selected)
                liquidColored(if (isDark()) Color.parseColor("#2E7FC2")
                    else Color.parseColor("#0F3B5C"), 999, bands = false)
                else liquidCard(999, bands = false)
            elevation = 0f; outlineProvider = null
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(9) }
            press(this); setOnClickListener { onClick() }
        }
    internal fun pill(text: String, bg: Int, fg: Int = Color.WHITE,
                     onClick: () -> Unit): Button = Button(this).apply {
        this.text = text; setTextColor(fg); isAllCaps = false
        // 长文案先降一档字号，半宽/大系统字体下再靠 fitSingleLine 自适应
        textSize = when { text.length > 18 -> 13f; text.length > 13 -> 14f; else -> 15f }
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = -0.01f
        stateListAnimator = null
        backgroundTintList = null // 去系统方框层，导出/导入同修
        if (Build.VERSION.SDK_INT >= 23) foreground = null
        // 液态玻璃按钮小表面关镜面带/内描边；999 真药丸圆角，
        // 15dp 在 52dp 高详情底部按钮上太方（Drawable 按高/2 封顶）
        background = if (bg == softFill || bg == cardBg)
            liquidCard(999, bands = false)
            else liquidColored(bg, 999, bands = false)
        // 半透明玻璃禁用系统 elevation：阴影透进玻璃成文字后浅白矩形
        elevation = 0f; outlineProvider = null
        // 单行不换行：半宽卡片里「添加」「风格偏好：…」曾被挤成两行
        fitSingleLine(this, 11f)
        minWidth = 0; minimumWidth = 0
        setPadding(dp(12), dp(8), dp(12), dp(8)); minHeight = 0; minimumHeight = 0
        press(this); setOnClickListener { onClick() }
    }
    internal fun hScroll(inner: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; clipToPadding = false
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(28)); addView(inner) }
    /** 页面背景渐变：根布局与每页共用，系统栏/inset 区域与
     *  页面同色衔接，不在胶囊下方留一条异色白条。 */
    internal fun pageBgDrawable() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        if (isDark()) intArrayOf(Color.parseColor("#232325"), paper,
            Color.parseColor("#0B0B0C"))
        else intArrayOf(Color.parseColor("#F8FBFD"), paper,
            Color.parseColor("#E2EBF2")))
    internal fun pageScroll(inner: View) = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        background = pageBgDrawable()
        addView(inner) }

    internal fun lineIcon(kind: Int, tint: Int, sizeDp: Int = 24,
                          filled: Boolean = false): LineIconView =
        LineIconView(this, kind, tint, filled).apply {
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashGuard.install(this)
        WidgetInstance.clear() // App 界面里写的是全局默认设置，不是某个实例
        super.onCreate(savedInstanceState); registerExitGuard()
        migrateRemovedSkin(this) // 旧液态玻璃皮肤/组件风格迁移
        val wid = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // 不在首开就弹通知权限：等用户真用番茄钟时再在详情里说明后申请。
        content = FrameLayout(this)
        // 底栏：宽毛玻璃胶囊（左右16/距底12）图标+文字常驻、选中药丸、
        // 按住放大拖选、快速横滑切页；内容延伸胶囊身后供虚化采样。
        navBar = makeNavBar() // 宽胶囊本体（UiBits）
        navBackdrop = makeNavBackdropLayer()
        navBackdropNext = makeNavBackdropLayer().apply { alpha = 0f }
        navWrap = FrameLayout(this).apply {
            if (Build.VERSION.SDK_INT >= 28) {
                // 系统阴影透进半透明玻璃形成横条（真机实锤），
                // 阴影色全透明，悬浮感靠 NavShadowView 自绘外侧阴影
                outlineAmbientShadowColor = Color.TRANSPARENT
                outlineSpotShadowColor = Color.TRANSPARENT }
            // 悬浮带覆盖全屏内容：胶囊 72 + 距底 12 + 探头 12。
            layoutParams = FrameLayout.LayoutParams(-1, dp(96),
                Gravity.BOTTOM)
            addView(NavShadowView(this@MainActivity).apply {
                isClickable = false; isFocusable = false
                elevation = 0f; outlineProvider = null
                layoutParams = FrameLayout.LayoutParams(-1, -1) })
            addView(navBackdrop); addView(navBackdropNext)
            navGlass = makeNavGlass(); addView(navGlass)
            navPill = makeNavPill(); addView(navPill)
            addView(navBar) // 图标文字最上层，放大不被药丸描边压
            // 系统导航栏 inset 加进带高，手势/三键都不遮胶囊
            setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                val bottom = insets.systemWindowInsetBottom
                v.setPadding(0, 0, 0, bottom)
                v.layoutParams = FrameLayout.LayoutParams(-1,
                    dp(96) + bottom, Gravity.BOTTOM)
                if (::navFade.isInitialized)
                    navFade.layoutParams = FrameLayout.LayoutParams(
                        -1, dp(96) + bottom, Gravity.BOTTOM)
                insets } }
        navWrap.clipChildren = false; navWrap.clipToPadding = false
        setupNavPillFade() // 药丸布局跟随 + 渐隐底衬 + 波浪（UiBits）
        navWrap.addView(navWave) // 底部波浪带，玻璃罩上、图标文字下
        // elevation 全 0 后 z 序靠添加顺序：波浪在药丸/图标之下
        navWrap.bringChildToFront(navPill); navWrap.bringChildToFront(navBar)
        rounded(navBackdrop, 34); rounded(navBackdropNext, 34); navReady = true
        setContentView(FrameLayout(this).apply {
            background = pageBgDrawable()
            clipChildren = false; clipToPadding = false
            addView(content, FrameLayout.LayoutParams(-1, -1))
            // 渐隐底衬夹在内容与胶囊之间，采样只画 content 不受影响
            addView(navFade, FrameLayout.LayoutParams(-1, dp(96), Gravity.BOTTOM))
            addView(navWrap)
            viewTreeObserver.addOnScrollChangedListener {
                scheduleNavBackdrop() }
            viewTreeObserver.addOnGlobalLayoutListener {
                scheduleNavBackdrop(0) } })
        val editWid = intent?.getIntExtra("edit_widget_id",
            AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (wid != AppWidgetManager.INVALID_APPWIDGET_ID ||
            editWid != AppWidgetManager.INVALID_APPWIDGET_ID) {
            // 配置页：拖出组件后只确认这一个；点已添加的组件进来单独改它。
            val target = if (wid != AppWidgetManager.INVALID_APPWIDGET_ID) wid else editWid
            if (wid != AppWidgetManager.INVALID_APPWIDGET_ID) setResult(RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
            navWrap.visibility = View.GONE
            if (navWaveReady()) navWave.setAllowed(false)
            content.addView(buildConfigure(target,
                editMode = wid == AppWidgetManager.INVALID_APPWIDGET_ID),
                FrameLayout.LayoutParams(-1, -1))
            // 桌面点内容直达编辑：设置页垫底，编辑弹窗直接打开
            intent?.getStringExtra("direct_content")?.let { directId ->
                content.post {
                    if (!isFinishing && !isDestroyed)
                        editWidgetContent(directId, target) {
                            rebuildConfigure(target,
                                wid == AppWidgetManager.INVALID_APPWIDGET_ID) } } }
            return
        }
        scheduleClockTick(this); scheduleWeatherRefresh(this)
        maybeRefreshWeather(this, AppWidgetManager.INVALID_APPWIDGET_ID)
        showTab(prefs(this).getInt("ui_tab", 0).coerceIn(0, 3), false)
        // 步数传感器不挡首屏，延迟读
        if (stepsPermissionGranted(this))
            Handler(mainLooper).postDelayed({ readStepsOnce(this) }, 1500)
        UpdateManager.handleInstallStatus(this, intent)
        // 不再一进 App 就弹风格偏好：改组件库顶部非弹窗引导，默认不打扰
        if (!prefs(this).getBoolean("onboarded", false))
            prefs(this).edit().putBoolean("onboarded", true).apply()
        UpdateManager.autoCheck(this)
    }

    // 已放置组件缓存：旧版每张卡片各查一次 IPC（37 次/页），现查一次缓存 3 秒
    internal var placedCache: Map<Class<*>, Int>? = null
    internal var placedCacheAt = 0L
    internal fun placedMap(force: Boolean = false): Map<Class<*>, Int> {
        val now = System.currentTimeMillis()
        if (!force) placedCache?.let {
            if (now - placedCacheAt < 3000) return it }
        val m = AppWidgetManager.getInstance(this)
        val map = widgets.associate { w -> w.cls to try {
            m.getAppWidgetIds(ComponentName(this, w.cls)).size
        } catch (e: Exception) { 0 } }
        placedCache = map; placedCacheAt = now; return map
    }
    internal fun placedCount(force: Boolean = false): Int =
        try { placedMap(force).values.sum() }
        catch (e: Exception) { -1 }

    // ---------- 风格偏好（不问性别，按想要的桌面感觉选，随时可改） ----------
    internal fun vibe() = prefs(this).getString("vibe", "") ?: ""
    internal fun vibeName() = when (vibe()) {
        "efficiency" -> "简约效率"; "soft" -> "温柔治愈"
        "cool" -> "酷感深色"; "anime" -> "动漫活力"; else -> "未选择" }
    internal fun quickIds(): List<String> = when (vibe()) {
        "efficiency" -> listOf("clock", "todo", "work", "calendar", "battery", "salary")
        "soft" -> listOf("photo", "love", "habit", "water", "quote", "pet", "calendar")
        "cool" -> listOf("clock", "analog", "earphone", "music", "steps", "battery")
        "anime" -> listOf("sticker", "pet", "decision", "lottery", "ocean", "photo")
        else -> listOf("clock", "calendar", "photo", "todo", "habit", "water") }
    internal fun applyVibe(key: String) {
        val e = prefs(this).edit().putString("vibe", key)
            .putBoolean("onboarded", true).putBoolean("palette_on", false)
        when (key) {
            "efficiency" -> e.putString("widget_style", "white")
                .putInt("theme_accent", 0xFF0071E3.toInt())
            "soft" -> e.putString("widget_style", "pastel")
                .putInt("theme_accent", 0xFFF15BB5.toInt())
            "cool" -> e.putString("widget_style", "dark")
                .putInt("theme_accent", 0xFF2FA8F0.toInt())
            "anime" -> e.putString("widget_style", "gradient")
                .putInt("theme_accent", 0xFF9B5DE5.toInt())
        }
        e.apply(); refreshAll(this)
    }
    internal fun showVibePicker(first: Boolean) {
        val root = col(20)
        root.addView(label(if (first) "先选个桌面感觉" else "风格偏好", 24f, ink, true))
        root.addView(label("选个喜欢的样子，风格和推荐会自动配好，随时能改。",
            13f, gray).apply { setLineSpacing(0f, 1.4f); setPadding(0, dp(8), 0, dp(6)) })
        lateinit var dialog: AlertDialog
        listOf(
            "efficiency" to "简约效率 — 白卡 · 时钟待办下班倒计时",
            "soft" to "温柔治愈 — 粉彩 · 相框纪念日打卡",
            "cool" to "酷感深色 — 暗色 · 表盘音乐",
            "anime" to "动漫活力 — 渐变 · 贴纸宠物").forEach { (key, text) ->
            val (icon, tint) = when (key) {
                "efficiency" -> 0 to Color.parseColor("#0071E3")
                "soft" -> 15 to Color.parseColor("#E5487C")
                "cool" -> 1 to Color.parseColor("#2FA8F0")
                else -> 4 to Color.parseColor("#9B5DE5") }
            root.addView(listRow(text, icon, tint,
                trailing = if (vibe() == key) "已选" else null) {
                applyVibe(key); dialog.dismiss()
                liquidToast(this, "已按「${vibeName()}」配好，可在主题调色页再调",
                    Toast.LENGTH_SHORT).show()
                showTab(if (first) 0 else tab, false)
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(60))
                .apply { topMargin = dp(11) } })
        }
        root.addView(pill("以后再说，我自己逛", cardBg, gray) {
            prefs(this).edit().putBoolean("onboarded", true).apply()
            dialog.dismiss(); if (first) showTab(0, false)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50))
            .apply { topMargin = dp(11) } })
        dialog = LiquidAlertBuilder(this).setView(pageScroll(root))
            .setCancelable(!first).create()
        dialog.show()
        dialog.window?.setBackgroundDrawable(liquidCard(28))
        dialog.window?.attributes?.windowAnimations = android.R.style.Animation_Dialog
    }
    internal fun touchRecent(id: String) {
        val cur = (prefs(this).getString("recent_ids", "") ?: "")
            .split(",").filter { it.isNotBlank() && it != id }
        prefs(this).edit().putString("recent_ids",
            (listOf(id) + cur).take(6).joinToString(",")).apply()
    }
    internal fun recentWidgets(): List<W> =
        (prefs(this).getString("recent_ids", "") ?: "").split(",")
            .mapNotNull { id -> widgets.find { it.id == id } }
    // 选组件 → 同页选样式 → 添加。详情页把三步收在一屏。
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean =
        handleNavSwipe(ev) { e -> handlePageDrag(e) { super.dispatchTouchEvent(it) } }

    internal fun showTab(i: Int, animate: Boolean) {
        darkCache = null // 外观可能刚改，重新判定一次后缓存
        // 底栏玻璃底和根布局底色只在 onCreate 设过，切深色后不刷会
        // 留一块浅色底栏、选中字白压浅蓝看不清，这里跟着外观一起刷
        if (::navGlass.isInitialized) navGlass.background = glass(34, bands = false)
        if (::navFade.isInitialized) navFade.background = navFadeDrawable()
        (content.parent as? View)?.background = pageBgDrawable()
        if (navWaveReady()) navWave.apply {
            setDarkMode(isDark()); refreshMotionPrefs() }
        // 系统栏与页面渐变两端同色：状态栏=渐变顶、导航栏=
        // 渐变底，胶囊下方 inset 区不再是一条异色白条
        try {
            window.statusBarColor = Color.parseColor(
                if (isDark()) "#232325" else "#F8FBFD")
            window.navigationBarColor = Color.parseColor(
                if (isDark()) "#0B0B0C" else "#E2EBF2")
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (isDark()) 0
                else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } catch (e: Throwable) { }
        findScroll(content.getChildAt(0))?.let { scrollPos[tab] = it.scrollY }
        val oldTab = tab
        // 起点是底栏当前 progress（手指处），不是旧页：旧版药丸
        // 先弹回旧页再滑、页面淡入上移，两条时钟看着不同步
        val startProgress = navProgress.coerceIn(0f, 3f)
        val willAnimate = animate && oldTab != i
        pagePrebuild?.let { content.removeCallbacks(it) }; pagePrebuild = null
        val cachedPage = takePrebuiltPage(i, willAnimate); pageCache.clear()
        navProgressAnimator?.cancel()
        tab = i; prefs(this).edit().putInt("ui_tab", i).apply()
        if (willAnimate) { navPrevTab = i; navHoldProgress = true }
        buildNav()
        val page: View = cachedPage ?: try { when (i) {
            0 -> buildLibrary(); 1 -> buildDesk()
            2 -> buildTheme(); else -> buildMine() } }
        catch (e: Throwable) {
            CrashGuard.log(this, "showTab:$i", e)
            pageScroll(col().apply {
                addView(label("这一页刚才出错了", 16f, ink, true))
                addView(label("点重试再打开一次。", 13f, gray)
                    .apply { setPadding(0, dp(8), 0, 0) })
                addView(pill("重试", accent(this@MainActivity)) {
                    showTab(i, false) }.apply {
                    layoutParams = LinearLayout.LayoutParams(-1, dp(50))
                        .apply { topMargin = dp(16) } })
            })
        }
        // 滚动底部留 108dp，最后一项能滚到胶囊上方完整可见。
        findScroll(page)?.apply {
            clipToPadding = false
            setPadding(paddingLeft, paddingTop, paddingRight, dp(108)) }
        val oldPage = content.getChildAt(0); if (!willAnimate) content.removeAllViews()
        if (willAnimate && i == 2) playSkinCardEntrance(page) // 点按进主题页错峰，刷新重建不播
        content.addView(page, FrameLayout.LayoutParams(-1, -1))
        // 保留每页滚动位置：换主题后不再跳回顶部
        findScroll(page)?.let { sv ->
            val y = scrollPos[i] ?: 0
            if (y > 0) sv.post { sv.scrollTo(0, y) } }
        if (willAnimate) {
            beginNavBackdropTransition()
            val w = content.width.toFloat().coerceAtLeast(1f)
            val dir = if (i > startProgress) 1f else -1f
            // 页面与底栏同一 f：新页滑入、旧页滑出、药丸逐帧对齐
            page.translationX = dir * w; setShowTabLayers(page, oldPage, true)
            // 不预采新页虚化：抓图+模糊不插进切页动画，落定闲时补
            val dist = kotlin.math.abs(i - startProgress)
            navProgressAnimator = android.animation.ValueAnimator
                .ofFloat(0f, 1f).apply {
                duration = (150 + 230 * dist).toLong().coerceIn(150, 380)
                interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
                addUpdateListener {
                    val f = it.animatedValue as Float
                    page.translationX = dir * w * (1f - f)
                    oldPage?.translationX = -dir * w * f
                    syncNavToPageProgress(
                        startProgress + (i - startProgress) * f,
                        kotlin.math.sin(Math.PI.toFloat() * f))
                    setNavBackdropProgress(f) }
                addListener(object :
                    android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(
                        a: android.animation.Animator) {
                        if (oldPage != null && oldPage !== page)
                            content.removeView(oldPage)
                        page.translationX = 0f; setShowTabLayers(page, oldPage, false)
                        syncNavToPageProgress(i.toFloat(), 0f)
                        finishNavBackdropProgress(true)
                        schedulePagePrebuild() }
                })
                start() }
            navHoldProgress = false
        } else {
            syncNavToPageProgress(i.toFloat(), 0f)
            settleNavBackdropFade() // 非动画切页直接采样
            backdropTransitioning = false; backdropToken++
            scheduleNavBackdrop(0); schedulePagePrebuild() }
    }

    internal fun doMatting(instanceId: Int = -1, after: () -> Unit) {
        val photos = customPhotos(this)
        if (photos.isEmpty()) {
            liquidToast(this, "先选一张照片再抠图", Toast.LENGTH_LONG).show()
            pickPhotos(after); return }
        val idx = ((prefs(this).getInt("photo_custom_idx", 0) % photos.size) +
            photos.size) % photos.size
        liquidToast(this, "抠图中…", Toast.LENGTH_SHORT).show()
        Thread {
            var ok = false
            try {
                val src = loadBitmap(photos[idx])
                if (src != null) {
                    val out = removeBackground(src)
                    java.io.FileOutputStream(mattedFile(this)).use {
                        out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    ok = mattedFile(this).length() > 0
                }
            } catch (e: Throwable) { CrashGuard.log(this, "matting", e) }
            runOnUiThread {
                if (ok) {
                    withWidgetInstance(instanceId) {
                        prefs(this).edit().putBoolean("photo_use_matted", true).apply() }
                    refreshAll(this)
                    liquidToast(this, "抠图完成，相框已换成透明贴纸",
                        Toast.LENGTH_LONG).show()
                } else liquidToast(this, "抠图失败，换一张试试",
                    Toast.LENGTH_LONG).show()
                after()
            }
        }.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int,
        permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            liquidToast(this, if (grantResults.firstOrNull() ==
                android.content.pm.PackageManager.PERMISSION_GRANTED)
                "通知已开启，番茄钟到时提醒" else "未开启通知，番茄钟到时不会提醒",
                Toast.LENGTH_SHORT).show()
        }
        if (requestCode == 72) {
            liquidToast(this, if (grantResults.firstOrNull() ==
                android.content.pm.PackageManager.PERMISSION_GRANTED)
                "蓝牙已授权，耳机岛会显示已连接设备"
                else "未授权蓝牙，耳机岛只显示未连接",
                Toast.LENGTH_SHORT).show()
            refreshAll(this)
        }
        if (requestCode == 71) {
            if (stepsPermissionGranted(this)) {
                readStepsOnce(this, force = true) { n ->
                    liquidToast(this,
                        if (n >= 0) "今日步数 $n" else "已授权，步数读取中",
                        Toast.LENGTH_SHORT).show() }
            } else liquidToast(this, "未授权，步数组件显示 --",
                Toast.LENGTH_SHORT).show()
            refreshAll(this)
        }
    }

    /** 选自选照片（组件库卡/详情/配置页/我的 共用）；选完回调刷新当前界面预览。 */
    internal fun pickPhotos(after: () -> Unit) {
        afterPick = after
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }, 42)
        } catch (e: Throwable) {
            afterPick = null
            liquidToast(this, "打不开选图，请重试", Toast.LENGTH_SHORT).show() }
    }

    /** 给某个组件（实例）选一张自定义背景图：单选，落盘到 widget_bg/，
     *  只影响这一个组件；instanceId=-1 时设为新添加组件的默认背景。 */
    internal fun pickWidgetBg(instanceId: Int, after: () -> Unit) {
        afterPickBg = after; pickBgInstance = instanceId
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, 45)
        } catch (e: Throwable) {
            afterPickBg = null
            liquidToast(this, "打不开选图，请重试", Toast.LENGTH_SHORT).show() }
    }

    /** 恋爱纪念日编辑：名字 + 在一起的日期，保存后刷新桌面组件。 */
    internal fun editLove(instanceId: Int = -1, after: () -> Unit) {
        val p = withWidgetInstance(instanceId) { prefs(this) }
        var selected = p.getLong("love_start", 0L)
        if (selected == 0L) selected = System.currentTimeMillis()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(6)) }
        var loveTitle = p.getString("love_title", "恋爱纪念日") ?: "恋爱纪念日"
        var saveLove: (Boolean) -> Unit = {}
        root.addView(label("这是什么日子", 13f, gray, true))
        val titleRow = row().apply { setPadding(0, dp(8), 0, dp(14)) }
        listOf("恋爱纪念日", "结婚纪念日", "相识纪念日", "重要日子").forEach { t ->
            titleRow.addView(chip(t, loveTitle == t) {
                loveTitle = t; saveLove(true)
            }) }
        root.addView(hScroll(titleRow))
        root.addView(label("显示名字（可留空显示「我们」，会显示在桌面上）", 13f, gray, true))
        val names = EditText(this).apply {
            hint = "如：阿蓝 ❤ 小鲸（可留空）"; setText(p.getString("love_names", "") ?: "")
            setSingleLine(true)
            textSize = 15f; setTextColor(ink); setHintTextColor(faint)
            background = inputBg()
            setPadding(dp(16), dp(13), dp(16), dp(13))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
                .apply { topMargin = dp(8); bottomMargin = dp(14) } }
        root.addView(names)
        var loveLastSaved = ""
        var loveAfterCalled = false
        saveLove = { notify: Boolean ->
            val cur = names.text.toString() + "|" + loveTitle + "|" + selected
            if (cur != loveLastSaved) {
                val cal = Calendar.getInstance().apply { timeInMillis = selected
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                p.edit().putString("love_names", names.text.toString().trim())
                    .putString("love_title", loveTitle)
                    .putLong("love_start", cal.timeInMillis).apply()
                refreshAll(this); loveLastSaved = cur
                if (notify) liquidToast(this, "纪念日已自动保存", Toast.LENGTH_SHORT).show() } }
        names.autosaveOnIdle { saveLove(true) }
        root.addView(label("开始的那天", 13f, gray, true))
        lateinit var dateBtn: Button
        fun dateText() = "" + SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
            .format(selected) + "（点我改，年月可跳转）"
        dateBtn = pill(dateText(), softFill, ink) {
            pickDateFast("开始的那天", selected,
                maxMillis = System.currentTimeMillis()) { picked ->
                selected = picked; dateBtn.text = dateText(); saveLove(true) }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50))
            .apply { topMargin = dp(8) } }
        root.addView(dateBtn)
        loveLastSaved = names.text.toString() + "|" + loveTitle + "|" + selected
        val dialog = LiquidAlertBuilder(this).setTitle("纪念日设置")
            .setView(root)
            .setPositiveButton("完成") { _, _ -> saveLove(true)
                if (!loveAfterCalled) { loveAfterCalled = true; after() } }
            .setNeutralButton("清除设置") { _, _ ->
                p.edit().remove("love_start").remove("love_names")
                    .remove("love_title").apply()
                refreshAll(this)
                loveLastSaved = names.text.toString() + "|" + loveTitle + "|" + selected
                liquidToast(this, "纪念日已清除", Toast.LENGTH_SHORT).show()
                if (!loveAfterCalled) { loveAfterCalled = true; after() } }
            .setNegativeButton("关闭") { _, _ -> saveLove(true)
                if (!loveAfterCalled) { loveAfterCalled = true; after() } }
            .create()
        dialog.setOnDismissListener { saveLove(false) }
        dialog.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 43 || requestCode == 44) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                if (requestCode == 43) exportBackup(uri) else importBackup(uri)
            }
            return
        }
        if (requestCode == 47) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                val bmp = decodePickedPhoto(uri)
                if (bmp == null) liquidToast(this, "这张图读取失败，换一张试试",
                    Toast.LENGTH_LONG).show()
                else showCrop(bmp, "裁切预览背景") { cropped ->
                    if (cropped != null) {
                        try {
                            FileOutputStream(java.io.File(filesDir, "desk_bg.jpg")).use {
                                cropped.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                            liquidToast(this, "预览背景已换成你的图片",
                                Toast.LENGTH_SHORT).show()
                            showTab(1, false)
                        } catch (e: Throwable) {
                            liquidToast(this, "保存失败，换一张试试",
                                Toast.LENGTH_LONG).show() }
                        cropped.recycle()
                    }
                }
            }
            return
        }
        if (requestCode == 45) {
            val cb = afterPickBg; afterPickBg = null
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                val bmp = decodePickedPhoto(uri)
                if (bmp == null) {
                    liquidToast(this, "这张图读取失败，换一张试试",
                        Toast.LENGTH_LONG).show(); cb?.invoke()
                } else showCrop(bmp, "裁切背景照片") { cropped ->
                    if (cropped != null) {
                        if (saveWidgetBgBitmap(cropped, pickBgInstance)) {
                            refreshAll(this)
                            liquidToast(this, if (pickBgInstance == -1)
                                "默认照片已设好" else "照片已设好，只影响这一个组件",
                                Toast.LENGTH_SHORT).show()
                        } else liquidToast(this, "保存失败，换一张试试",
                            Toast.LENGTH_LONG).show()
                        cropped.recycle()
                    }
                    cb?.invoke()
                }
            } else cb?.invoke()
            return
        }
        if (requestCode != 42) return
        val cb = afterPick; afterPick = null
        if (resultCode != RESULT_OK) { cb?.invoke(); return }
        val uris = mutableListOf<Uri>()
        data?.clipData?.let { cd ->
            for (i in 0 until cd.itemCount) cd.getItemAt(i).uri?.let { uris.add(it) } }
        if (uris.isEmpty()) data?.data?.let { uris.add(it) }
        val picked = uris.distinct()
        if (picked.isEmpty()) { cb?.invoke(); return }
        val existing = customPhotos(this).size
        var room = PHOTO_MAX - existing
        if (room <= 0) {
            liquidToast(this, "照片已满 $PHOTO_MAX 张，去「我的」长按缩略图删几张再添加",
                Toast.LENGTH_LONG).show()
            cb?.invoke(); return
        }
        // 逐张自由裁切后再存，取消的不存这一张
        val queue = picked.toMutableList()
        var saved = 0; var failed = 0; var skipped = 0
        fun finish() {
            if (saved > 0) {
                val e = prefs(this).edit().putBoolean("photo_custom", true)
                if (existing == 0) e.putInt("photo_custom_idx", 0)
                e.apply(); refreshAll(this)
            }
            val msg = StringBuilder()
            if (saved > 0) msg.append("已添加 $saved 张照片（共 ${existing + saved}/$PHOTO_MAX）")
            else msg.append("没有添加成功")
            if (skipped > 0) msg.append("，超出上限的 $skipped 张未添加")
            if (failed > 0) msg.append("，$failed 张读取失败")
            liquidToast(this, msg.toString(), Toast.LENGTH_LONG).show()
            if (cb != null) cb.invoke() else if (tab == 3) showTab(3, false)
        }
        fun next() {
            if (queue.isEmpty()) { finish(); return }
            if (room <= 0) { skipped += queue.size; queue.clear(); finish(); return }
            val uri = queue.removeAt(0)
            val bmp = decodePickedPhoto(uri)
            if (bmp == null) { failed++; next(); return }
            val title = if (picked.size > 1)
                "裁切照片（还剩 ${queue.size + 1} 张）" else "裁切照片"
            showCrop(bmp, title) { cropped ->
                if (cropped != null) {
                    if (saveCustomPhotoBitmap(cropped)) { saved++; room-- }
                    else failed++
                    cropped.recycle()
                }
                next()
            }
        }
        next()
    }

    /** 解码选中的图：最长边封顶 1600（裁切后还够清晰），采样防 OOM。
     *  返回的位图由调用方 recycle；失败返回 null。 */
    internal fun decodePickedPhoto(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val probe = contentResolver.openInputStream(uri) ?: return null
            probe.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1600 ||
                bounds.outHeight / (sample * 2) >= 1600) sample *= 2
            val input = contentResolver.openInputStream(uri) ?: return null
            val bmp = input.use {
                BitmapFactory.decodeStream(it, null,
                    BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: return null
            val longest = maxOf(bmp.width, bmp.height)
            if (longest > 1600) {
                val ratio = 1600f / longest
                val scaled = Bitmap.createScaledBitmap(bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1), true)
                if (scaled !== bmp) bmp.recycle()
                scaled
            } else bmp
        } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }

    /** 裁好的自选图落盘到 photos/（JPEG 88）。调用方负责 recycle。 */
    internal fun saveCustomPhotoBitmap(bmp: Bitmap): Boolean {
        val dest = nextPhotoFile(this) ?: return false
        var ok = false
        try {
            FileOutputStream(dest).use {
                ok = bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } catch (e: Exception) { ok = false }
        if (!ok || dest.length() == 0L) { dest.delete(); return false }
        return true
    }

    /** 把裁好的图存成这个组件实例的专属背景。调用方负责 recycle。 */
    internal fun saveWidgetBgBitmap(bmp: Bitmap, instanceId: Int): Boolean {
        val dir = java.io.File(filesDir, "widget_bg")
        if (!dir.exists()) dir.mkdirs()
        val name = if (instanceId == -1) "bg_default.jpg" else "bg_$instanceId.jpg"
        val dest = java.io.File(dir, name)
        var ok = false
        try {
            FileOutputStream(dest).use {
                ok = bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } catch (e: Exception) { ok = false }
        if (!ok || dest.length() == 0L) { dest.delete(); return false }
        withWidgetInstance(instanceId) {
            prefs(this).edit().putString("widget_bg_file", "widget_bg/$name").apply() }
        return true
    }

    // 手动添加：教程展开状态、轻提示和回 App 时的组件数量基线
    internal var manualGuideExpanded: Boolean? = null
    internal var pendingGuideScroll = false
    internal var pendingGuideScrollDelay = 90L
    internal var manualAddHint: View? = null
    override fun onPause() { super.onPause()
        if (navWaveReady()) navWave.setAllowed(false) // 息屏/后台停波浪
        dismissManualAddHint()
        // 只在主界面记录基线；配置页不覆盖，避免刚放好的组件被吞掉提示
        if (::navWrap.isInitialized && navWrap.visibility == View.VISIBLE) {
            val count = placedCount(force = true)
            if (count >= 0) prefs(this).edit()
                .putInt("last_placed_count", count).apply()
        }
    }
    @Deprecated("旧系统返回走这里，新系统走 registerExitGuard")
    override fun onBackPressed() = confirmExit()
    override fun onResume() {
        super.onResume()
        if (navWaveReady()) navWave.setAllowed(true)
        // 退出再回来（退后台或进程被回收重建）底栏按当前页对齐：
        // 切页动画在后台被打断时药丸/选中色可能停在半路，这里
        // 无动画/拖动时直接贴齐 tab，不与正在进行的手势抢位置
        if (::navWrap.isInitialized && navWrap.visibility == View.VISIBLE &&
            navProgressAnimator?.isRunning != true &&
            !pageDragging && !pageSettling && !navTouching)
            syncNavToPageProgress(tab.toFloat(), 0f)
        scheduleNavBackdrop(0)
        // 回到 App 时组件变多就提示已添加；数量变化同时让教程区
        // 按新数量自动收起/重新展开。配置页不判定，等回主界面再说。
        if (::navWrap.isInitialized && navWrap.visibility == View.VISIBLE) {
            val count = placedCount(force = true)
            val last = prefs(this).getInt("last_placed_count", -1)
            if (count >= 0) {
                if (last >= 0 && count != last) {
                    manualGuideExpanded = null
                    if (count > last) liquidToast(this,
                        if (count - last == 1) "已添加组件"
                        else "已添加 ${count - last} 个组件",
                        Toast.LENGTH_SHORT).show()
                    if (tab == 0 && content.childCount > 0)
                        showTab(0, false)
                }
                prefs(this).edit()
                    .putInt("last_placed_count", count).apply()
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        WidgetInstance.clear()
        setIntent(intent)
        val editWid = intent.getIntExtra("edit_widget_id",
            AppWidgetManager.INVALID_APPWIDGET_ID)
        if (editWid != AppWidgetManager.INVALID_APPWIDGET_ID) {
            navWrap.visibility = View.GONE
            content.removeAllViews()
            content.addView(buildConfigure(editWid, editMode = true),
                FrameLayout.LayoutParams(-1, -1))
            intent.getStringExtra("direct_content")?.let { directId ->
                content.post {
                    if (!isFinishing && !isDestroyed)
                        editWidgetContent(directId, editWid) {
                            rebuildConfigure(editWid, true) } } }
            return
        }
        val wid = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID)
        if (wid != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
            navWrap.visibility = View.GONE
            content.removeAllViews()
            content.addView(buildConfigure(wid), FrameLayout.LayoutParams(-1, -1))
            return
        }
        UpdateManager.handleInstallStatus(this, intent)
    }
}
