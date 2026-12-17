package com.example.jumphero

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private enum class State { MENU, PLAYING, GAMEOVER, WIN }

    private var thread: Thread? = null
    @Volatile private var running = false

    // ورودی
    @Volatile private var left = false
    @Volatile private var right = false
    @Volatile private var jump = false
    @Volatile private var tapRequested = false

    // وضعیت بازی
    private var state = State.MENU
    private var levelIndex = 0
    private var level: Level = Levels.make(0)
    private var lives = 3
    private var score = 0
    private var scoreAtLevelStart = 0
    private var camX = 0f
    private var time = 0f
    private var message = ""
    private var messageTimer = 0f

    // بازیکن
    private var px = 2f
    private var py = 8f
    private var vx = 0f
    private var vy = 0f
    private val pw = 0.75f
    private val ph = 0.95f
    private var onGround = false
    private var jumpReady = true
    private var facing = 1

    // قلم‌ها
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        setShadowLayer(6f, 0f, 3f, Color.argb(160, 0, 0, 0))
    }
    private val rect = RectF()
    private val path = Path()

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    // ---------- چرخه حیات ----------
    override fun surfaceCreated(h: SurfaceHolder) {
        running = true
        thread = Thread(this).also { it.start() }
    }

    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}

    override fun surfaceDestroyed(h: SurfaceHolder) {
        running = false
        thread?.join()
        thread = null
    }

    override fun run() {
        var last = System.nanoTime()
        while (running) {
            val now = System.nanoTime()
            var dt = (now - last) / 1e9f
            last = now
            if (dt > 0.05f) dt = 0.05f

            if (tapRequested) {
                tapRequested = false
                if (state != State.PLAYING) startGame()
            }
            if (state == State.PLAYING) update(dt)
            time += dt

            if (holder.surface.isValid) {
                val c = holder.lockCanvas()
                if (c != null) {
                    try {
                        renderFrame(c)
                    } finally {
                        holder.unlockCanvasAndPost(c)
                    }
                }
            }
            val spent = (System.nanoTime() - now) / 1_000_000
            if (spent < 16) {
                try { Thread.sleep(16 - spent) } catch (_: InterruptedException) {}
            }
        }
    }

    // ---------- شروع و مراحل ----------
    private fun startGame() {
        levelIndex = 0
        lives = 3
        score = 0
        loadLevel()
        state = State.PLAYING
    }

    private fun loadLevel() {
        level = Levels.make(levelIndex)
        scoreAtLevelStart = score
        px = 2f; py = 8f; vx = 0f; vy = 0f
        onGround = false
        facing = 1
        camX = 0f
    }

    private fun loseLife() {
        lives--
        if (lives <= 0) {
            state = State.GAMEOVER
        } else {
            score = scoreAtLevelStart
            loadLevel()
            message = "دوباره تلاش کن!"
            messageTimer = 1.5f
        }
    }

    private fun nextLevel() {
        levelIndex++
        if (levelIndex >= Levels.COUNT) {
            state = State.WIN
        } else {
            loadLevel()
            message = "مرحله ${levelIndex + 1}"
            messageTimer = 2f
        }
    }

    // ---------- منطق بازی ----------
    private fun update(dt: Float) {
        val steps = max(1, ceil(dt / (1f / 90f)).toInt())
        val h = dt / steps
        for (i in 0 until steps) {
            if (state != State.PLAYING) return
            step(h)
        }
        if (messageTimer > 0) messageTimer -= dt

        val viewW = if (height > 0) width / (height / 12f) else 20f
        camX = px - viewW * 0.35f
        camX = max(0f, min(camX, level.cols - viewW))
    }

    private fun step(dt: Float) {
        val dir = if (left && !right) -1 else if (right && !left) 1 else 0
        val target = dir * 6.2f
        vx += (target - vx) * min(1f, 14f * dt)
        if (dir != 0) facing = dir

        if (jump && onGround && jumpReady) {
            vy = -15.5f
            onGround = false
            jumpReady = false
        }
        if (!jump) {
            jumpReady = true
            if (vy < -5f) vy = -5f
        }

        vy = min(vy + 38f * dt, 25f)
        val prevBottom = py + ph

        px += vx * dt
        collideX()
        py += vy * dt
        collideY()

        // سقوط
        if (py > level.rows + 1) {
            loseLife()
            return
        }

        // سکه‌ها
        for (c in level.coins) {
            if (!c.taken && abs((px + pw / 2) - c.x) < 0.6f && abs((py + ph / 2) - c.y) < 0.7f) {
                c.taken = true
                score += 10
            }
        }

        // دشمن‌ها
        for (e in level.enemies) {
            if (!e.alive) continue
            e.x += e.vx * dt
            val ahead = if (e.vx > 0) e.x + e.w + 0.05f else e.x - 0.05f
            val wall = level.isSolid(floor(ahead).toInt(), floor(e.y + e.h / 2).toInt())
            val ground = level.isSolid(floor(ahead).toInt(), floor(e.y + e.h + 0.1f).toInt())
            if (wall || !ground) e.vx = -e.vx

            val overlap = px < e.x + e.w && px + pw > e.x && py < e.y + e.h && py + ph > e.y
            if (overlap) {
                if (vy > 0 && prevBottom <= e.y + 0.35f) {
                    e.alive = false
                    vy = -11f
                    score += 50
                } else {
                    loseLife()
                    return
                }
            }
        }

        // پرچم پایان مرحله
        if (px + pw > level.flagX + 0.5f) {
            score += 100
            nextLevel()
        }
    }

    private fun collideX() {
        val top = floor(py).toInt()
        val bot = floor(py + ph - 0.001f).toInt()
        if (vx > 0) {
            val tx = floor(px + pw).toInt()
            for (ty in top..bot) {
                if (level.isSolid(tx, ty)) { px = tx - pw - 0.0001f; vx = 0f; break }
            }
        } else if (vx < 0) {
            val tx = floor(px).toInt()
            for (ty in top..bot) {
                if (level.isSolid(tx, ty)) { px = tx + 1f + 0.0001f; vx = 0f; break }
            }
        }
    }

    private fun collideY() {
        val l = floor(px + 0.001f).toInt()
        val r = floor(px + pw - 0.001f).toInt()
        onGround = false
        if (vy > 0) {
            val ty = floor(py + ph).toInt()
            for (tx in l..r) {
                if (level.isSolid(tx, ty)) { py = ty - ph - 0.0001f; vy = 0f; onGround = true; break }
            }
        } else if (vy < 0) {
            val ty = floor(py).toInt()
            for (tx in l..r) {
                if (level.isSolid(tx, ty)) { py = ty + 1f + 0.0001f; vy = 0f; break }
            }
        }
    }

    // ---------- لمس ----------
    private fun ctrl(i: Int): FloatArray {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = min(w, h) * 0.11f
        return when (i) {
            0 -> floatArrayOf(r * 1.6f, h - r * 1.5f, r)
            1 -> floatArrayOf(r * 4.3f, h - r * 1.5f, r)
            else -> floatArrayOf(w - r * 1.8f, h - r * 1.6f, r * 1.15f)
        }
    }

    private fun hit(i: Int, x: Float, y: Float): Boolean {
        val c = ctrl(i)
        val dx = x - c[0]
        val dy = y - c[1]
        return sqrt(dx * dx + dy * dy) < c[2] * 1.4f
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val action = e.actionMasked
        if (action == MotionEvent.ACTION_DOWN && state != State.PLAYING) {
            tapRequested = true
            return true
        }
        var l = false
        var r = false
        var j = false
        if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
            for (i in 0 until e.pointerCount) {
                if (action == MotionEvent.ACTION_POINTER_UP && i == e.actionIndex) continue
                val x = e.getX(i)
                val y = e.getY(i)
                if (hit(0, x, y)) l = true
                if (hit(1, x, y)) r = true
                if (hit(2, x, y)) j = true
            }
        }
        left = l
        right = r
        jump = j
        return true
    }

    // ---------- رسم ----------
    private fun color(c: Int): Paint { fill.color = c; fill.style = Paint.Style.FILL; return fill }

    private fun renderFrame(c: Canvas) {
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val t = h / 12f
        val viewW = w / t

        // آسمان
        c.drawRect(0f, 0f, w, h, color(Color.rgb(110, 198, 255)))
        c.drawRect(0f, h * 0.55f, w, h, color(Color.rgb(160, 224, 255)))

        c.save()
        c.scale(t, t)

        // تپه‌ها و ابرها (حرکت آهسته‌تر)
        for (i in -1..8) {
            val hx = i * 14f - (camX * 0.35f) % 14f
            c.drawCircle(hx + 5f, 10.5f, 4.2f, color(Color.rgb(120, 200, 120)))
            c.drawCircle(hx + 11f, 10.8f, 3.2f, color(Color.rgb(100, 185, 105)))
        }
        for (i in -1..6) {
            val cx = i * 11f - (camX * 0.2f) % 11f
            val cy = 1.6f + (i and 1) * 1.4f
            val cp = color(Color.argb(230, 255, 255, 255))
            c.drawCircle(cx + 2f, cy, 0.8f, cp)
            c.drawCircle(cx + 2.9f, cy - 0.3f, 1.0f, cp)
            c.drawCircle(cx + 3.9f, cy, 0.8f, cp)
        }

        c.translate(-camX, 0f)

        // بلوک‌ها
        val c0 = max(0, camX.toInt())
        val c1 = min(level.cols - 1, (camX + viewW).toInt() + 1)
        for (ty in 0 until level.rows) {
            for (tx in c0..c1) {
                if (!level.solid[ty][tx]) continue
                val x = tx.toFloat()
                val y = ty.toFloat()
                c.drawRect(x, y, x + 1.02f, y + 1.02f, color(Color.rgb(150, 100, 60)))
                c.drawRect(x + 0.12f, y + 0.5f, x + 0.45f, y + 0.62f, color(Color.rgb(125, 82, 48)))
                c.drawRect(x + 0.58f, y + 0.78f, x + 0.9f, y + 0.9f, color(Color.rgb(125, 82, 48)))
                if (!level.isSolid(tx, ty - 1) || ty == 0) {
                    c.drawRect(x, y, x + 1.02f, y + 0.26f, color(Color.rgb(76, 175, 80)))
                    c.drawRect(x, y + 0.26f, x + 1.02f, y + 0.32f, color(Color.rgb(56, 142, 60)))
                }
            }
        }

        // پرچم
        val fx = level.flagX.toFloat()
        c.drawRect(fx + 0.45f, 4.5f, fx + 0.6f, 10f, color(Color.rgb(230, 230, 230)))
        path.reset()
        path.moveTo(fx + 0.6f, 4.6f)
        path.lineTo(fx + 2.0f, 5.2f)
        path.lineTo(fx + 0.6f, 5.9f)
        path.close()
        c.drawPath(path, color(Color.rgb(255, 87, 87)))
        c.drawCircle(fx + 0.52f, 4.45f, 0.22f, color(Color.rgb(255, 215, 0)))

        // سکه‌ها
        for (co in level.coins) {
            if (co.taken) continue
            if (co.x < camX - 1 || co.x > camX + viewW + 1) continue
            val squeeze = abs(sin(time * 4f + co.x))
            val rw = 0.12f + 0.25f * squeeze
            rect.set(co.x - rw, co.y - 0.3f, co.x + rw, co.y + 0.3f)
            c.drawOval(rect, color(Color.rgb(255, 200, 30)))
            rect.set(co.x - rw * 0.5f, co.y - 0.2f, co.x + rw * 0.5f, co.y + 0.2f)
            c.drawOval(rect, color(Color.rgb(255, 232, 120)))
        }

        // دشمن‌ها
        for (e in level.enemies) {
            if (!e.alive) continue
            if (e.x < camX - 2 || e.x > camX + viewW + 2) continue
            rect.set(e.x, e.y + 0.15f, e.x + e.w, e.y + e.h)
            c.drawRoundRect(rect, 0.3f, 0.3f, color(Color.rgb(142, 68, 173)))
            val sp = color(Color.rgb(100, 40, 130))
            for (k in 0..2) {
                val sx = e.x + 0.12f + k * 0.3f
                path.reset()
                path.moveTo(sx, e.y + 0.22f)
                path.lineTo(sx + 0.14f, e.y - 0.1f)
                path.lineTo(sx + 0.28f, e.y + 0.22f)
                path.close()
                c.drawPath(path, sp)
            }
            val ex = if (e.vx < 0) 0.0f else 0.1f
            c.drawCircle(e.x + 0.28f + ex, e.y + 0.42f, 0.14f, color(Color.WHITE))
            c.drawCircle(e.x + 0.58f + ex, e.y + 0.42f, 0.14f, color(Color.WHITE))
            val dx = if (e.vx < 0) -0.04f else 0.04f
            c.drawCircle(e.x + 0.28f + ex + dx, e.y + 0.44f, 0.07f, color(Color.BLACK))
            c.drawCircle(e.x + 0.58f + ex + dx, e.y + 0.44f, 0.07f, color(Color.BLACK))
        }

        // بازیکن
        if (state != State.MENU) drawPlayer(c)

        c.restore()

        // نمایش اطلاعات
        textPaint.textSize = t * 0.55f
        textPaint.textAlign = Paint.Align.LEFT
        c.drawText("Score  $score", t * 0.5f, t * 0.9f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        c.drawText("Level  ${levelIndex + 1}/${Levels.COUNT}", w / 2f, t * 0.9f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        c.drawText("Lives  $lives", w - t * 0.5f, t * 0.9f, textPaint)
        textPaint.textAlign = Paint.Align.CENTER

        if (messageTimer > 0 && state == State.PLAYING) {
            textPaint.textSize = t * 1.1f
            c.drawText(message, w / 2f, h * 0.35f, textPaint)
        }

        if (state == State.PLAYING) drawControls(c)

        when (state) {
            State.MENU -> overlay(c, "قهرمان پرش", "برای شروع صفحه را لمس کن", w, h, t)
            State.GAMEOVER -> overlay(c, "باختی!", "امتیاز: $score  ·  برای شروع دوباره لمس کن", w, h, t)
            State.WIN -> overlay(c, "تو برنده شدی!", "امتیاز: $score  ·  برای بازی دوباره لمس کن", w, h, t)
            else -> {}
        }
    }

    private fun overlay(c: Canvas, title: String, sub: String, w: Float, h: Float, t: Float) {
        c.drawRect(0f, 0f, w, h, color(Color.argb(140, 10, 25, 40)))
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = t * 1.7f
        c.drawText(title, w / 2f, h * 0.42f, textPaint)
        textPaint.textSize = t * 0.7f
        c.drawText(sub, w / 2f, h * 0.58f, textPaint)
    }

    private fun drawPlayer(c: Canvas) {
        val f = facing.toFloat()
        val moving = abs(vx) > 0.5f && onGround
        val swing = if (moving) sin(time * 16f) * 0.12f else 0f
        val cxp = px + pw / 2f

        // پاها
        val legs = color(Color.rgb(35, 50, 80))
        rect.set(cxp - 0.28f + swing, py + ph - 0.25f, cxp - 0.04f + swing, py + ph)
        c.drawRoundRect(rect, 0.06f, 0.06f, legs)
        rect.set(cxp + 0.04f - swing, py + ph - 0.25f, cxp + 0.28f - swing, py + ph)
        c.drawRoundRect(rect, 0.06f, 0.06f, legs)

        // شال
        val scarf = color(Color.rgb(255, 143, 0))
        val sx = if (facing > 0) px - 0.3f else px + pw
        val wave = sin(time * 9f) * 0.05f
        rect.set(sx, py + 0.38f + wave, sx + 0.3f, py + 0.55f + wave)
        c.drawRoundRect(rect, 0.06f, 0.06f, scarf)

        // بدن
        rect.set(px, py + 0.08f, px + pw, py + ph - 0.18f)
        c.drawRoundRect(rect, 0.26f, 0.26f, color(Color.rgb(0, 172, 193)))
        rect.set(px + 0.12f, py + 0.5f, px + pw - 0.12f, py + ph - 0.22f)
        c.drawRoundRect(rect, 0.16f, 0.16f, color(Color.rgb(128, 222, 234)))
        c.drawRect(px + 0.02f, py + 0.42f, px + pw - 0.02f, py + 0.52f, scarf)

        // چشم
        val ex = cxp + f * 0.14f
        c.drawCircle(ex - 0.1f, py + 0.28f, 0.12f, color(Color.WHITE))
        c.drawCircle(ex + 0.12f, py + 0.28f, 0.12f, color(Color.WHITE))
        c.drawCircle(ex - 0.1f + f * 0.04f, py + 0.3f, 0.06f, color(Color.BLACK))
        c.drawCircle(ex + 0.12f + f * 0.04f, py + 0.3f, 0.06f, color(Color.BLACK))
    }

    private fun drawControls(c: Canvas) {
        val fg = color(Color.argb(170, 255, 255, 255))
        for (i in 0..2) {
            val k = ctrl(i)
            val pressed = (i == 0 && left) || (i == 1 && right) || (i == 2 && jump)
            c.drawCircle(k[0], k[1], k[2], color(Color.argb(if (pressed) 130 else 70, 255, 255, 255)))
            val s = k[2] * 0.42f
            path.reset()
            when (i) {
                0 -> { path.moveTo(k[0] - s, k[1]); path.lineTo(k[0] + s, k[1] - s); path.lineTo(k[0] + s, k[1] + s) }
                1 -> { path.moveTo(k[0] + s, k[1]); path.lineTo(k[0] - s, k[1] - s); path.lineTo(k[0] - s, k[1] + s) }
                else -> { path.moveTo(k[0], k[1] - s); path.lineTo(k[0] - s, k[1] + s); path.lineTo(k[0] + s, k[1] + s) }
            }
            path.close()
            c.drawPath(path, fg)
        }
    }
}
