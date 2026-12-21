package cn.widgetisland.app

import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.SeekBar
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

// 页面区左右滑动跟手：手指拖多少、页面走多少（相邻页在侧边
// 一起露出来），松手按位移/速度吸附到相邻页或回位。
// 与底栏手势分工：底栏上按住是放大拖选，页面区横拖是切页；
// 横向滚动条/滑杆/输入框上的横拖不抢，纵向滚动不抢。

/** 落点在横滑控件（分类条、Dock、滑杆、输入框）上时不启动切页。 */
internal fun MainActivity.pageDragExcluded(rawX: Float, rawY: Float): Boolean {
    val loc = IntArray(2); content.getLocationOnScreen(loc)
    fun walk(v: View, x: Float, y: Float): Boolean {
        if (v.tag == "pageDragExclude") return true
        if (v !is ViewGroup) return v is SeekBar || v is EditText
        for (i in v.childCount - 1 downTo 0) {
            val c = v.getChildAt(i)
            if (c.visibility != View.VISIBLE) continue
            // 命中坐标必须减滚动偏移：页面滚下去后调色盘滑杆
            // 实际位置上移，不减 scroll 会误判落点、拖滑杆变切页
            val cx = x - c.left - c.translationX + v.scrollX
            val cy = y - c.top - c.translationY + v.scrollY
            if (cx >= 0 && cx < c.width && cy >= 0 && cy < c.height) {
                if (c is HorizontalScrollView || c is SeekBar ||
                    c is EditText || c.tag == "pageDragExclude") return true
                if (walk(c, cx, cy)) return true
            }
        }
        return false
    }
    return walk(content, rawX - loc[0], rawY - loc[1])
}

internal fun MainActivity.buildTabPage(i: Int): View {
    val page = when (i) {
        0 -> buildLibrary(); 1 -> buildDesk()
        2 -> buildTheme(); else -> buildMine() }
    findScroll(page)?.apply {
        clipToPadding = false
        setPadding(paddingLeft, paddingTop, paddingRight, dp(108))
        val y = scrollPos[i] ?: 0
        if (y > 0) post { scrollTo(0, y) } }
    return page
}

/** 空闲预建其余页：切页落定后延时逐个建好放缓存，横滑首帧
 *  直接贴上、点按跳转直接复用，不在手指已动/动画首帧现建整页
 *  （桌面预览/主题页最重，现建一帧几十毫秒，页面停、手指走，
 *  看着就是不同步/生硬）。相邻页优先（横滑马上要用），其余页
 *  随后慢慢建（从组件库点跳主题页也能命中缓存，不再同步现建）。
 *  缓存只活到下一次 showTab，数据/主题变化不会拿旧页。 */
internal fun MainActivity.schedulePagePrebuild() {
    pagePrebuild?.let { content.removeCallbacks(it) }
    val forTab = tab
    val targets = listOf(forTab - 1, forTab + 1,
        forTab - 2, forTab + 2, forTab - 3, forTab + 3)
        .filter { it in 0..3 }
    var idx = 0
    lateinit var step: Runnable
    step = Runnable {
        if (tab != forTab || pageDragging || pageSettling) return@Runnable
        if (idx < targets.size) {
            val t = targets[idx++]
            if (t !in pageCache) try {
                val page = buildTabPage(t)
                // 空闲时顺手预量预排：只建视图树不量不排的话，
                // 快滑首帧贴上相邻页要整页 measure/layout（几百
                // 个 View），手指已走几十 dp 页面还停在原地，
                // 就是快滑不跟手的主因之一。尺寸与 content 一致
                // 时贴上后量测走缓存，首帧只剩绘制
                if (content.width > 0 && content.height > 0) {
                    page.measure(
                        View.MeasureSpec.makeMeasureSpec(
                            content.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(
                            content.height, View.MeasureSpec.EXACTLY))
                    page.layout(0, 0, content.width, content.height)
                }
                pageCache[t] = page
            } catch (e: Throwable) { CrashGuard.log(this, "prebuild:$t", e) }
            // 相邻页紧接着建（横滑马上要用），非相邻页拉开间隔
            // 慢慢建，不在用户刚落定想操作时连着堵主线程
            content.postDelayed(step,
                if (kotlin.math.abs(t - forTab) == 1) 60 else 240)
        }
    }
    pagePrebuild = step
    // 延后到真闲下来再预建：落定后 100ms 就建重页，用户
    // 紧接着连滑时建页正堵在起手帧；320ms 内按下会取消
    content.postDelayed(step, 320)
}

/** 主题页皮肤卡错峰渐入：12 张卡（+随机组合按钮）按序淡入
 *  上移，不再整片一下子跳出来。必须在页面露面前一刻触发
 *  （点按 showTab 贴页前、滑动贴相邻页前），不能在建页时
 *  播——空闲预建的页建好时用户还没进来，动画在后台播完，
 *  露面时照样整片跳出，另外三页的 enter() 是建页即播，
 *  主题页卡多且在首屏，照搬没用。每卡独立硬件层，动画期
 *  只做合成不逐帧重绘渐变/阴影/字体，不抢滑动跟手的帧；
 *  播完清层。刷新重建（showTab 不带动画）不触发，选皮肤
 *  后页面不重播一遍。 */
internal fun MainActivity.playSkinCardEntrance(page: View) {
    val cards = mutableListOf<Pair<Int, View>>()
    fun walk(v: View) {
        (v.tag as? String)?.takeIf { it.startsWith("skinCard:") }
            ?.substringAfter(':')?.toIntOrNull()
            ?.let { cards.add(it to v) }
        if (v is ViewGroup) for (k in 0 until v.childCount)
            walk(v.getChildAt(k))
    }
    walk(page)
    cards.sortBy { it.first }
    cards.forEach { (i, card) ->
        card.animate().cancel()
        card.alpha = 0f; card.translationY = dp(14).toFloat()
        card.scaleX = 0.985f; card.scaleY = 0.985f
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        card.animate().alpha(1f).translationY(0f)
            .scaleX(1f).scaleY(1f)
            .setStartDelay(i * 36L).setDuration(440)
            .setInterpolator(
                android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f))
            .withEndAction {
                card.setLayerType(View.LAYER_TYPE_NONE, null) }
            .start() }
}

/** 拖动方向变了/刚起拖：把相邻页贴在侧边，旧的撤掉。
 *  优先用空闲预建缓存，没有才现建。 */
private fun MainActivity.ensurePageNeighbor(dx: Float) {
    // 吸附动画中方向已定，不换相邻页（动画首帧 dx 可能为 0，
    // 换页会把已建好的相邻页撤掉、落定变回位）
    if (pageSettling || dx == 0f) return
    val target = tab + if (dx < 0) 1 else -1
    if (target !in 0..3) {
        pageNeighbor?.let { content.removeView(it)
            if (pageNeighborTab in 0..3) pageCache[pageNeighborTab] = it }
        pageNeighbor = null; pageNeighborTab = -1; return }
    if (pageNeighborTab == target && pageNeighbor != null) return
    pageNeighbor?.let { content.removeView(it)
        if (pageNeighborTab in 0..3) pageCache[pageNeighborTab] = it }
    val page = pageCache.remove(target) ?: try {
        buildTabPage(target) } catch (e: Throwable) {
        CrashGuard.log(this, "pageDrag:$target", e); null }
    pageNeighbor = page; pageNeighborTab = if (page != null) target else -1
    if (page != null) {
        // 滑动露面也错峰：贴上前先把皮肤卡压到初始态，
        // 随页面滑入逐张淡入，不等落定后整片跳出
        if (target == 2) playSkinCardEntrance(page)
        content.addView(page,
        FrameLayout.LayoutParams(-1, -1))
        if (pageDragging) page.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        // 拖动中不采相邻页虚化：抓图遍历整页+模糊无论延后
        // 多少都落在手指移动中途抢帧。玻璃冻结上一帧，
        // 落定后闲时异步补采（见 FrostedGlass），页面不等它
    }
}

/** 实时位移：当前页走 dx，相邻页贴在 dx 的侧边；边缘无相邻页
 *  时橡皮筋阻尼。底栏不单独播动画：把位移换算成连续页码
 *  progress=tab-dx/页宽，每帧 syncNavToPageProgress 同步药丸/
 *  放大/选中色。settleFraction>=0 是吸附动画帧，放大随之衰减，
 *  页面落定那帧底栏同时落定，不慢半拍。 */
internal fun MainActivity.applyPageDragOffset(dx: Float,
    settleFraction: Float = -1f) {
    val w = content.width.toFloat().coerceAtLeast(1f)
    val current = content.getChildAt(0) ?: return
    ensurePageNeighbor(dx)
    val effective = if (pageNeighbor == null)
        sign(dx) * dp(72) * (1f - exp(-abs(dx) / dp(180).toFloat()))
        else dx.coerceIn(-w, w)
    pageDragDx = effective
    current.translationX = effective
    pageNeighbor?.translationX =
        effective + (if (dx < 0) w else -w)
    // 胶囊本身不再横移：旧版轻移 0.05 倍，吸附切页时位移涨到
    // 16dp、落定瞬间弹回 0，底栏像被甩一下；液态感交给药丸拉伸
    navWrap.translationX = 0f
    setNavBackdropProgress(
        if (pageNeighbor == null) 0f else abs(effective) / w)
    val progress = tab - effective / w
    val amp = when {
        pageNeighbor == null -> 0f // 边缘橡皮筋：药丸不动不放大
        settleFraction >= 0f -> 1f - settleFraction.coerceIn(0f, 1f)
        else -> 1f }
    // 药丸位置与页面进度严格同步：页面滑多少比例，药丸就走
    // 多少格（拖一半药丸在两项正中间）。上一轮只走 45% 行程
    // 虽不抢眼，但药丸/放大峰值始终慢页面半格，真机看着就是
    // 不同步；不抢眼靠拉伸/放大收敛（见 syncNavToPageProgress
    // 的 0.05 拉伸与 0.65 放大），不靠位置打折。
    // 页面位移上面已立即生效（跟手不等人），底栏同步合并到
    // 本帧绘制前只算一次：快滑时触摸采样比刷新快，一帧多个
    // MOVE 逐个算底栏（着色/放大/波浪）纯属重复劳动，抢掉
    // 页面绘制的主线程时间就是掉帧跳步
    pageNavSyncProgress = progress; pageNavSyncAmp = amp
    if (!pageNavSyncPending) {
        pageNavSyncPending = true
        val gen = pageNavSyncGen
        content.postOnAnimation {
            pageNavSyncPending = false
            if (gen == pageNavSyncGen)
                syncNavToPageProgress(pageNavSyncProgress,
                    pageNavSyncAmp)
        }
    }
}

/** 点按跳转复用空闲预建页：主题页同步现建（皮肤卡+调色盘+
 *  字体卡）堵动画首帧，点下去先顿再滑就是生硬，另外三页现建
 *  轻看不出；预建页已预量预排，拿来直接滑。缓存只活到下一次
 *  showTab，主题/外观改动都经 showTab 刷新清缓存，不会拿旧页。 */
internal fun MainActivity.takePrebuiltPage(i: Int,
    willAnimate: Boolean): View? =
    if (willAnimate) pageCache.remove(i)?.takeIf { it.parent == null }
    else null

/** 点按切页动画期两页走硬件层只做合成，不逐帧重绘皮肤卡
 *  渐变/阴影/自定义字体（主题页首屏全是这类卡，逐帧重绘滑入
 *  一顿一顿）；落定恢复默认层，与横拖 setPageDragLayers 同理。 */
internal fun setShowTabLayers(page: View, oldPage: View?, on: Boolean) {
    val type = if (on) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
    page.setLayerType(type, null); oldPage?.setLayerType(type, null)
}

private fun MainActivity.setPageDragLayers(on: Boolean) {
    // 拖动中两页走硬件层：位移只做合成，不每帧重绘整页
    // 液态玻璃/阴影，快滑不掉帧；落定恢复默认层释放显存
    val type = if (on) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
    content.getChildAt(0)?.setLayerType(type, null)
    pageNeighbor?.setLayerType(type, null)
}

private fun MainActivity.finishPageDrag(commit: Boolean) {
    // 作废还没跑的合并同步：落定终态下面直接钉死，旧 progress
    // 的排队回调再跑会把药丸拽回半路
    pageNavSyncGen++; pageNavSyncPending = false
    val current = content.getChildAt(0)
    val neighbor = pageNeighbor
    val target = pageNeighborTab
    pageNeighbor = null; pageNeighborTab = -1
    setPageDragLayers(false)
    if (navWaveReady()) navWave.setDragHold(false)
    pageDragging = false; pageSettling = false; pageCandidate = false
    pageDragDx = 0f; pageAnimator = null
    navWrap.translationX = 0f
    if (commit && neighbor != null && target in 0..3) {
        // 相邻页直接转正，不重建、不跳帧；虚化交叉淡入新页
        findScroll(current)?.let { scrollPos[tab] = it.scrollY }
        content.removeView(current)
        if (current != null) pageCache[tab] = current
        neighbor.translationX = 0f
        tab = target
        prefs(this).edit().putInt("ui_tab", target).apply()
        navPrevTab = target // 药丸已随页面进度到位，不再重复滑
        // 不重建底栏：buildNav 新建的 item 宽度为 0，placeNavPill
        // 要 postOnAnimation 等下一帧才落位，药丸会晚页面一帧再跳；
        // 颜色/粗体已由逐帧同步算好，只补 isSelected 状态即可
        for (i in 0 until navBar.childCount)
            navBar.getChildAt(i).isSelected = i == target
        syncNavToPageProgress(target.toFloat(), 0f)
        finishNavBackdropProgress(true)
        schedulePagePrebuild()
    } else {
        neighbor?.let { content.removeView(it)
            if (target in 0..3) pageCache[target] = it }
        current?.translationX = 0f
        // 回位吸附最后一帧 progress 已回到 tab，这里只钉死终态，
        // 不再另播药丸动画慢半拍
        syncNavToPageProgress(tab.toFloat(), 0f)
        finishNavBackdropProgress(false)
        schedulePagePrebuild()
    }
}

/** 松手吸附：位移过 24% 页宽或甩动速度够快就切页，否则回位。 */
internal fun MainActivity.settlePageDrag(velocityX: Float) {
    val w = content.width.toFloat().coerceAtLeast(1f)
    val dx = pageDragDx
    val fling = abs(velocityX) > dp(380) &&
        sign(velocityX) == sign(dx) && abs(dx) > dp(16)
    val commit = pageNeighbor != null &&
        (abs(dx) > w * 0.24f || fling)
    pageSettleCommit = commit
    val target = if (commit) sign(dx) * w else 0f // 沿拖动方向落定，符号反了松手页面会反向滑
    pageSettling = true
    val dist = abs(target - dx)
    pageAnimator?.cancel()
    pageAnimator = ValueAnimator.ofFloat(dx, target).apply {
        // 吸附初速对齐松手速度：二次缓出 f=1-(1-t)^2 起点
        // 斜率恰为 2，duration=2*dist/v 时动画初速=手指速度，
        // 之后平滑减速落定。旧版 PathInterpolator(0.22,1,
        // 0.36,1) 起点斜率约 4.5 却按 2.2 反推时长，松手
        // 瞬间页面窜到手指速度两倍再急刹，快滑尤其明显，
        // 看着就是页面不跟手、自己往前冲
        duration = if (abs(velocityX) > dp(380))
            (dist / abs(velocityX) * 2000f).toLong().coerceIn(90, 340)
        else (130 + 160 * dist / w).toLong().coerceIn(130, 290)
        interpolator = android.view.animation.Interpolator { t ->
            1f - (1f - t) * (1f - t) }
        addUpdateListener {
            // 吸附每一帧都带动画进度，底栏与页面同帧落定
            applyPageDragOffset(it.animatedValue as Float,
                it.animatedFraction) }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: android.animation.Animator) {
                if (pageSettling) finishPageDrag(commit) }
        })
        start()
    }
}

/** 页面区手势入口（dispatchTouchEvent 里底栏之后调用）。
 *  返回 true 表示已接管（起拖后取消子项触摸，防误点/纵滚）。 */
internal fun MainActivity.handlePageDrag(ev: MotionEvent,
    superDispatch: (MotionEvent) -> Boolean): Boolean {
    if (!navReady || navWrap.visibility != View.VISIBLE ||
        content.childCount == 0) return superDispatch(ev)
    when (ev.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            // 按下先清掉一切闲时活：待排的玻璃采样、相邻页预建
            // 都不许在起手帧插队；淡入中的玻璃瞬间落定
            cancelNavBackdropWork(); settleNavBackdropFade()
            pagePrebuild?.let { content.removeCallbacks(it) }
            pagePrebuild = null
            // 吸附/点按切页动画可打断：旧版吸附中不接新触摸，
            // 每次滑完都要等动画+玻璃完整生效才能再滑，就是
            // 卡手。cancel 同步触发落定终态，随即接新一拖
            if (pageSettling) pageAnimator?.cancel()
            if (navProgressAnimator?.isRunning == true)
                navProgressAnimator?.cancel()
            // 打断落定会顺手排一次补采，手指还按着，再取消一次
            cancelNavBackdropWork()
            pageCandidate = !navTouching &&
                !pageDragExcluded(ev.rawX, ev.rawY)
            pageTouchX = ev.rawX; pageTouchY = ev.rawY
            pageVelocity?.recycle()
            pageVelocity = VelocityTracker.obtain()
                .also { it.addMovement(ev) }
        }
        MotionEvent.ACTION_MOVE -> {
            pageVelocity?.addMovement(ev)
            if (pageDragging) {
                applyPageDragOffset(ev.rawX - pageTouchX)
                return true
            }
            if (pageCandidate && !navTouching) {
                val dx = ev.rawX - pageTouchX
                val dy = ev.rawY - pageTouchY
                if (abs(dy) > dp(12) && abs(dy) > abs(dx) * 1.4f)
                    pageCandidate = false // 纵向滚动，放行
                // 起拖门槛 4dp 且位移全额跟随：旧版 8dp 门槛+
                // 扣掉起拖位移，增量虽 1:1，页面却全程比手指
                // 慢 8dp 以上、起手还要等手指走满门槛才动，
                // 真机就是黏滞不跟手。门槛降到 4dp 后起手几乎
                // 立刻动，页面位移=手指位移（绝对误差为 0），
                // 首帧最多补 4dp、慢拖也看不出跳
                else if (abs(dx) > dp(4) && abs(dx) > abs(dy) * 1.2f) {
                    pageDragging = true; pageCandidate = false
                    pagePrebuild?.let { content.removeCallbacks(it) }
                    setPageDragLayers(true)
                    if (navWaveReady()) navWave.setDragHold(true)
                    // 冻结虚化：拖动中不采样半截页面，落定交叉淡入
                    beginNavBackdropTransition()
                    pageBackdropToken = backdropToken
                    val cancel = MotionEvent.obtain(ev).apply {
                        action = MotionEvent.ACTION_CANCEL }
                    superDispatch(cancel); cancel.recycle()
                    applyPageDragOffset(dx)
                    return true
                }
            }
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            if (pageDragging) {
                pageVelocity?.addMovement(ev)
                // 松手位置先补到位：最后一帧 MOVE 到 UP 之间手指
                // 还在走，不补吸附就从旧位移起步、像被拽回去
                if (ev.actionMasked == MotionEvent.ACTION_UP)
                    applyPageDragOffset(ev.rawX - pageTouchX)
                pageVelocity?.computeCurrentVelocity(1000)
                val vx = if (ev.actionMasked == MotionEvent.ACTION_UP)
                    pageVelocity?.xVelocity ?: 0f else 0f
                pageVelocity?.recycle(); pageVelocity = null
                settlePageDrag(vx)
                return true
            }
            pageCandidate = false
            pageVelocity?.recycle(); pageVelocity = null
            // 按下时取消的闲时补采，松手后重新排（仍是闲时才跑）
            scheduleNavBackdrop(260); schedulePagePrebuild()
        }
    }
    return superDispatch(ev)
}
