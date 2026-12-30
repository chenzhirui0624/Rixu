package cn.rixu.daily

/**
 * Sampling actual render completions captures backpressure in eglSwapBuffers
 * even on drivers where frame submission itself is asynchronous. Rendering
 * stays demand driven. Never try to make up a backlog after being paused.
 */
internal class FramePacer {
    var level = 0
        private set
    var fps = 0
        private set
    private var mode = -1
    private var initialLevel = 0
    /** A CPU renderer cannot sustain a full-resolution first second. Start at the
     * lower tier there and keep measuring real frames in case there is headroom. */
    fun bootstrap(software:Boolean){
        val nextLevel=if(software)3 else 0
        if(nextLevel!=initialLevel){
            initialLevel=nextLevel;mode=-1;stop()
        }
    }
    private var scene = -1
    private var next = 0L
    private var sampledAt = 0L
    private var initialCount = 0L
    private var measuredNanos = 0L
    private var completions = 0L
    private var clearWindows = 0
    private var strainedWindows = 0
    private var lastDrop = 0L
    private var raisedAt = 0L
    private var sawFrameAt = 0L
    private var slowSwap = false
    private var settleNanos = 11_000_000_000L

    fun stop() {
        next = 0L
        sampledAt = 0L
        sawFrameAt = 0L
        // Keep earned headroom while the map is open. Paused time itself is
        // not part of a sample and never qualifies for a recovery.
        strainedWindows = 0
    }
    fun observe(now: Long, count: Long, setting: Int, area: Int, fast: Boolean, interacting:Boolean=false): Boolean {
        val typical = when (setting) {
            1 -> if (fast) 24 else 12
            2 -> if (fast) 60 else 24
            // During manual travel on capable hardware, give the default
            // mode a 60 Hz input window. At tier two preserve readable scene
            // detail by settling at 30 rather than chasing another downscale.
            else -> when {
                !fast -> 15
                interacting && initialLevel==0 && (mode!=setting||level<2) -> 60
                else -> 30
            }
        }
        val reset = setting != mode
        val target = if (!reset && level == 4) minOf(typical,if(fast)30 else 12) else typical
        if (reset) {
            mode = setting
            level = initialLevel
            raisedAt = 0L; settleNanos = 11_000_000_000L
            lastDrop = if(initialLevel>0)now else 0L
        }
        if(reset||target!=fps){
            next=0L;measuredNanos=0L;completions=0L;strainedWindows=0
            sawFrameAt=0L;slowSwap=false
            if(reset)clearWindows=0
        }
        // A steady average can hide a single expensive swap or upload during a
        // crossing. Include this gap in the decision to probe a higher tier, even
        // when it straddles two scenes. Never lower quality for this alone.
        if(sawFrameAt==0L)sawFrameAt=now
        if(fast){
            val delivered=maxOf(1L,count-initialCount)
            val budget=maxOf(56_000_000L,2_550_000_000L/target)
            if((now-sawFrameAt)/delivered>budget)slowSwap=true
        }
        if(count!=initialCount)sawFrameAt=now
        // Stitch valid presentation spans across area changes. Reset the two
        // anchors at a boundary, without counting time in a map or loading screen.
        val valid=!reset&&target==fps&&area>=0&&area==scene&&sampledAt!=0L
        if(valid){
            measuredNanos+=maxOf(0L,now-sampledAt)
            completions+=maxOf(0L,count-initialCount)
        }
        fps=target;scene=area;sampledAt=now;initialCount=count
        if(!valid||measuredNanos<460_000_000L)return reset
        val elapsed=measuredNanos
        val ratio=(completions*1e9)/(elapsed*target)
        // Severe stalls call for a quicker reduction. A small dip gets a full
        // sample window to distinguish a single blocking swap from overload.
        if (elapsed < 920_000_000L && (!fast || ratio >= .73)) return false
        val old = level
        val clean = !slowSwap
        slowSwap=false
        measuredNanos=0L;completions=0L
        // Sustained near misses (for example 52 of 60) can be very visible.
        // Isolated asset uploads or a single missed vsync must not soften the image.
        strainedWindows=if(fast&&ratio<.918)strainedWindows+1 else 0
        if (ratio < .82 || (level<4&&strainedWindows>=2)) {
            // 30 fps can be sustainable even when 60 is not. If returning
            // to the next tier immediately fails, back off instead of
            // reallocating targets and surging every eleven seconds.
            if (old < 4) {
                settleNanos = if (raisedAt > 0 && now - raisedAt < 4_000_000_000L)
                    minOf(44_000_000_000L, settleNanos * 2) else 11_000_000_000L
                raisedAt = 0L
            }
            level = (level + if (ratio < .55) 2 else 1).coerceAtMost(4)
            strainedWindows = 0
            clearWindows = 0
            lastDrop = now
        } else {
            // Don't scale up when the lower idle cap is hiding a bottleneck.
            if (fast && clean && ratio >= .953 && level > (if(initialLevel==3)2 else 0)) clearWindows++ else clearWindows = 0
            if (clearWindows >= 7 && now - lastDrop >= settleNanos) {
                if (raisedAt > 0) settleNanos = 11_000_000_000L
                raisedAt = now
                level--
                clearWindows = 0
            }
        }
        return level != old
    }

    fun due(now: Long): Boolean {
        val interval = 1_000_000_000L / fps
        if (now < next - 1_200_000L) return false
        next = if (next == 0L || now - next >= interval) now + interval else next + interval
        return true
    }
}


internal fun renderScale(w:Int,h:Int,limit:Int):Float=
    minOf(1f,limit/minOf(w,h).toFloat(),(limit*2.14f)/maxOf(w,h))
internal fun renderLimit(mode:Int,level:Int):Int {
    val full=if(mode==1)580 else 860
    val factor=when(level){4->37;3->46;2->60;1->78;else->100}
    return ((full*factor+50)/100).coerceAtLeast(320)
}
