package cn.widgetisland.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// 鲸鱼宠物：定稿小蓝鲸分层素材（投影/身体含表情/喷水三层叠加），
// 背景透明、不套风格底板，只做 2×2。指标（喝水/步数/番茄钟）按
// appWidgetId 保存（ScopedPrefs 实例作用域），默认喝水。
// 类名沿用 PetWidget：已放置的旧宠物组件覆盖安装后原地变成
// 鲸鱼宠物，不被启动器移除，旧数据（pet_* 等）一律不动。

/** 截图测试注入当前时间用；正常运行恒为 null。 */
internal var whaleNowOverride: Calendar? = null

const val WHALE_POMO_GOAL = 4 // 番茄指标每日目标（个），喷水档位按完成度算

data class WhaleState(
    val metric: String,          // water / steps / pomo
    val face: String,            // happy / sleepy / thirsty / nodata
    val spout: Int,              // 0..3
    val text: String,            // 底部一行文案
    val pct: Int,                // 完成度 %（nodata 为 -1）
    val desc: String             // 无障碍描述
)

fun whaleFaceRes(face: String): Int = when (face) {
    "sleepy" -> R.drawable.whale_sleepy
    "thirsty" -> R.drawable.whale_thirsty
    else -> R.drawable.whale_happy
}

fun whaleSpoutRes(spout: Int): Int = when (spout.coerceIn(0, 3)) {
    0 -> R.drawable.spout_0
    1 -> R.drawable.spout_1
    2 -> R.drawable.spout_2
    else -> R.drawable.spout_3
}

/** 喷水档位：0%→0，1–33%→1，34–66%→2，67%+→3。 */
fun whaleSpoutFor(pct: Int): Int = when {
    pct <= 0 -> 0
    pct <= 33 -> 1
    pct <= 66 -> 2
    else -> 3
}

fun whaleMetric(c: Context): String =
    prefs(c).getString("whale_metric", "water") ?: "water"

/**
 * 当前状态。22:00–次日 6:00 困了（喷水至少 1 档）；白天喝水完成度
 * <30% 且已过 14:00 渴了，其余开心；步数/番茄白天一律开心。
 * 没数据/设备不支持：开心 + 2 档 +「点我去设置」，不显示 0%。
 */
fun whaleState(c: Context, cal: Calendar = whaleNowOverride
        ?: Calendar.getInstance()): WhaleState {
    val p = prefs(c)
    val metric = whaleMetric(c)
    val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(cal.time)
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val night = hour >= 22 || hour < 6

    var pct = -1
    var progress = ""   // 无障碍里的进度说法
    var happyText = ""
    when (metric) {
        "steps" -> {
            val steps = todaySteps(c)
            if (stepsSensorAvailable(c) && stepsPermissionGranted(c) &&
                steps >= 0) {
                val goal = p.getInt("step_goal", 10000).coerceIn(1000, 50000)
                pct = steps * 100 / goal
                progress = "今天走了 $steps 步"
                happyText = progress
            }
        }
        "pomo" -> {
            val n = if (p.getString("pomo_day", "") == today)
                p.getInt("pomo_done_n", 0) else 0
            pct = n * 100 / WHALE_POMO_GOAL
            progress = "今天专注了 $n 个番茄"
            happyText = progress
        }
        else -> {
            val n = if (p.getString("water_day", "") == today)
                p.getInt("water_n", 0) else 0
            val goal = p.getInt("water_goal", 8).coerceIn(1, 20)
            pct = n * 100 / goal
            // 百分比只用于喷水档位和无障碍描述；胶囊文字显示杯数，
            // 超过目标照实显示（如已喝 9/8 杯），不封顶
            progress = "今天喝水完成 $pct%"
            happyText = "已喝 $n/$goal 杯"
        }
    }
    if (pct < 0) return WhaleState(metric, "nodata", 2, "点我去设置", -1,
        "小鲸鱼，还没有数据，点击去设置")
    val spout = whaleSpoutFor(pct)
    return when {
        // 喝水指标文字始终显示真实杯数（困了/渴了也一样，点 +1
        // 后立刻能看到新数字）；步数/番茄困了仍显示「困啦」
        night -> WhaleState(metric, "sleepy", maxOf(1, spout),
            if (metric == "water") happyText else "困啦", pct,
            "小鲸鱼，$progress，困了，点击摸一摸")
        metric == "water" && pct < 30 && hour >= 14 ->
            WhaleState(metric, "thirsty", spout, happyText, pct,
                "小鲸鱼，$progress，想喝水了，点击摸一摸")
        else -> WhaleState(metric, "happy", spout, happyText, pct,
            "小鲸鱼，$progress，很开心，点击摸一摸")
    }
}

class PetWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_whale)
        val p = prefs(c)
        val st = whaleState(c)
        // 步数指标：有权限时顺手读一次传感器（30 秒防抖在
        // readStepsOnce 里，读到变化会回调刷新本组件）
        if (st.metric == "steps" && stepsPermissionGranted(c) &&
            stepsSensorAvailable(c)) readStepsOnce(c)
        // 摸一摸/+1 杯的临时反应帧：反应期内任何刷新都保持这一帧，
        // goAsync 到时再推真实状态；进程被杀也不会卡在反应帧
        val reacting = System.currentTimeMillis() <
            p.getLong("whale_react_until", 0L)
        val face = if (reacting) "happy" else st.face
        val spout = if (reacting)
            p.getInt("whale_react_spout", st.spout) else st.spout
        // 反应帧只临时换表情和喷水，文字始终显示真实数据
        // （不再用「嘿嘿」/「已记录」替换）
        val text = st.text
        // 三层叠加：投影、身体、喷水，全部 setImageViewResource
        v.setImageViewResource(R.id.whale_shadow, R.drawable.whale_shadow)
        v.setImageViewResource(R.id.whale_body, whaleFaceRes(face))
        v.setImageViewResource(R.id.whale_spout, whaleSpoutRes(spout))
        v.setTextViewText(R.id.whale_text, text)
        // 底部胶囊恒为深色半透明 + 白字，不随系统深浅色变，
        // 保证压在任意壁纸上都可读（胶囊不透明度见 drawable 注释）
        v.setTextColor(R.id.whale_text, 0xFFFFFFFF.toInt())
        v.setContentDescription(R.id.root, st.desc)
        v.setContentDescription(R.id.whale_stage, st.desc)
        // 有 +1 杯时文案限宽给按钮留位；没按钮时胶囊只包文字居中，
        // 文案可放宽、左右内边距对称
        val showCup = st.metric == "water" && st.face != "nodata"
        // 撤销窗口只看截止时间戳判定：进程在窗口内被回收、goAsync
        // 推回按钮那步没执行时，按钮会停在「撤销」，但窗口过期后
        // 任何一次后续刷新（30 分钟周期、数据变化推送、点宠物、
        // 重启后首次更新）build 时都会恢复「+1 杯」，不会一直卡住；
        // 最坏停在「撤销」到下一次刷新（≤30 分钟，见 react 注释）
        val undoing = showCup && System.currentTimeMillis() <
            p.getLong("whale_undo_until", 0L)
        val density = c.resources.displayMetrics.density
        // 文字区放宽到 90dp：「已喝 11/20 杯」在 78dp 下会被省略号
        // 截成「已喝 11…」（真机反馈）；配合 autosize 缩字号单行显示
        v.setInt(R.id.whale_text, "setMaxWidth",
            ((if (showCup) 90 else 124) * density).toInt())
        v.setViewPadding(R.id.whale_text, (7 * density).toInt(), 0,
            ((if (showCup) 2 else 7) * density).toInt(), 0)
        if (st.face == "nodata") {
            // 唯一跳转：没数据时点组件打开这个组件的设置页
            val pi = openApp(c, 105)
            v.setOnClickPendingIntent(R.id.root, pi)
            v.setOnClickPendingIntent(R.id.whale_stage, pi)
            v.setOnClickPendingIntent(R.id.whale_text, pi)
            v.setOnClickPendingIntent(R.id.whale_capsule, pi)
            v.setViewVisibility(R.id.whale_cup, View.GONE)
        } else {
            // 点宠物=摸一摸，组件内完成不跳转
            val tap = broadcast(c, PetWidget::class.java, "WHALE_TAP", 104)
            v.setOnClickPendingIntent(R.id.root, tap)
            v.setOnClickPendingIntent(R.id.whale_stage, tap)
            v.setOnClickPendingIntent(R.id.whale_text, tap)
            v.setOnClickPendingIntent(R.id.whale_capsule, tap)
            if (st.metric == "water") {
                v.setViewVisibility(R.id.whale_cup, View.VISIBLE)
                if (undoing) {
                    // +1 成功后 3 秒内按钮变「撤销」，天然防连点 +1
                    v.setTextViewText(R.id.whale_cup_text, "撤销")
                    v.setOnClickPendingIntent(R.id.whale_cup,
                        broadcast(c, PetWidget::class.java, "WHALE_UNDO", 107))
                    v.setContentDescription(R.id.whale_cup, "撤销刚才记录的一杯")
                } else {
                    v.setTextViewText(R.id.whale_cup_text, "+1 杯")
                    v.setOnClickPendingIntent(R.id.whale_cup,
                        broadcast(c, PetWidget::class.java, "WHALE_CUP", 106))
                    v.setContentDescription(R.id.whale_cup, "记录一杯水")
                }
            } else v.setViewVisibility(R.id.whale_cup, View.GONE)
        }
        return v
    }

    override fun handleReceive(c: Context, intent: Intent) {
        val p = prefs(c)
        val now = System.currentTimeMillis()
        when (intent.action) {
            "cn.widgetisland.app.WHALE_TAP" -> {
                // 1.5 秒内重复点击忽略（反应期内不重触发）
                if (now < p.getLong("whale_react_until", 0L)) return
                val st = whaleState(c)
                if (st.face == "nodata") return
                react(c, (st.spout + 1).coerceAtMost(3))
            }
            "cn.widgetisland.app.WHALE_CUP" -> {
                // 撤销窗口内不响应 +1（按钮此时是「撤销」）；3 秒
                // 防连点保留为兜底
                if (now < p.getLong("whale_undo_until", 0L)) return
                if (now - p.getLong("whale_last_cup", 0L) < 3000L) return
                if (whaleMetric(c) != "water") return
                // 现有喝水记录逻辑同口径：water_n+1，杯量用现有
                // 默认值 water_ml（250ml），上限与喝水组件一致；
                // 记错可在喝水组件点重置/改目标（数据层有撤销）
                val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
                    .format(java.util.Date())
                val n0 = if (p.getString("water_day", "") == today)
                    p.getInt("water_n", 0) else 0
                val goal = p.getInt("water_goal", 8).coerceIn(1, 20)
                val n = (n0.coerceAtLeast(0) + 1)
                    .coerceAtMost(maxOf(12, goal))
                // 同步落盘（commit 而非 apply）：写完立刻推画面，
                // 数字与点击几乎同时变化，不等异步写盘
                // 撤销窗口 3 秒：窗口内按钮显示「撤销」
                p.edit().putString("water_day", today).putInt("water_n", n)
                    .putLong("whale_last_cup", now)
                    .putLong("whale_undo_until", now + 3000L)
                    .putString("whale_undo_day", today).commit()
                val st = whaleState(c)
                // 先立即推本组件（反应帧表情/喷水 + 新杯数文字 +
                // 「撤销」按钮），不经过 refreshAll 的 250ms 防抖、
                // 也不重建全部组件；goAsync 分两段推回（见 react）
                react(c, (st.spout + 1).coerceAtMost(3), undoWindow = true)
                // 其他读 water_n 的组件点对点立即推送，同样不走
                // refreshAll：喝水组件（WidgetsDaily.WaterWidget）、// 其余鲸鱼实例。清实例作用域后 push 逐个
                // 实例按各自设置刷；App 内预览（PreviewPage）在打开
                // 时现读数据，不需要推送
                withWidgetInstance(
                    AppWidgetManager.INVALID_APPWIDGET_ID) {
                    WaterWidget().push(c)
                    PetWidget().push(c)
                }
            }
            "cn.widgetisland.app.WHALE_UNDO" -> {
                // 只在撤销窗口内、且是同一天记录的那一杯才减；
                // 快速点两次撤销：第一次已清窗口，第二次直接忽略，
                // 只减 1 杯
                if (now >= p.getLong("whale_undo_until", 0L)) return
                val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
                    .format(java.util.Date())
                if (p.getString("whale_undo_day", "") != today) return
                if (p.getString("water_day", "") != today) return
                val n = (p.getInt("water_n", 0) - 1).coerceAtLeast(0)
                // 同步落盘；清撤销窗口和防连点，按钮立刻恢复「+1 杯」
                // 且可马上再记；清反应帧，不做摸一摸反应
                p.edit().putInt("water_n", n)
                    .putLong("whale_undo_until", 0L)
                    .putLong("whale_last_cup", 0L)
                    .putLong("whale_react_until", 0L).commit()
                push(c)
                // 喝水/其余鲸鱼实例点对点立即推送，不用 refreshAll
                withWidgetInstance(
                    AppWidgetManager.INVALID_APPWIDGET_ID) {
                    WaterWidget().push(c)
                    PetWidget().push(c)
                }
            }
            else -> return
        }
    }

    /** 反应帧：只临时换开心表情 + 喷水高一档，文字始终真实数据，
     *  约 1.5 秒后恢复。不改数据、不起 Service、不加闹钟：goAsync
     *  在 onReceive 里等 1.5 秒再推回真实帧，总时长 3 秒内。
     *  进程在这 1.5 秒内被回收的最坏情况：等待线程随进程消失、
     *  推回真实帧那一步不执行，组件会停在反应帧（开心表情 +
     *  高一档喷水，文字仍是真实杯数，不丢数据）；但反应帧只靠
     *  whale_react_until 时间戳判定，过期后任何一次后续刷新
     *  （30 分钟周期更新、喝水/步数/番茄数据变化推送、再点
     *  一次宠物或 +1 杯、重启后首次更新）构建时都会按真实状态
     *  出图，自动恢复，不会永久卡住。 */
    private fun react(c: Context, spout: Int, undoWindow: Boolean = false) {
        val id = WidgetInstance.current()
        prefs(c).edit()
            .putLong("whale_react_until", System.currentTimeMillis() + 1500L)
            .putInt("whale_react_spout", spout).apply()
        push(c)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        Thread {
            try {
                // 先等 1.5 秒推一次恢复表情（按钮仍是「撤销」）；
                // +1 的撤销窗口再等 1.5 秒推一次恢复「+1 杯」按钮。
                // 总时长约 3 秒（≤5 秒），不起 Service、不加闹钟。
                // 进程中途被回收的最坏情况同上：停在反应帧/「撤销」
                // 按钮，时间戳过期后下一次刷新（≤30 分钟周期）恢复
                Thread.sleep(1500L)
                withWidgetInstance(id) { push(c) }
                if (undoWindow) {
                    Thread.sleep(1500L)
                    withWidgetInstance(id) { push(c) }
                }
            } catch (e: Throwable) {
                CrashGuard.log(c, "whaleReact", e)
            } finally {
                try { pending.finish() } catch (e: Throwable) { }
            }
        }.start()
    }
}
