package cn.rixu.daily

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.Choreographer

/**
 * Vsync only, never a busy loop. A short layout or an in-app sheet finishing
 * its animation should not hold an otherwise ready 3D surface. The UI owns
 * start and stop. Only this looper drives the pacer while a ticket is active.
 */
internal class DisplayPulse(private val tick:(Long)->Unit){
    private var worker:HandlerThread?=null
    private var handler:Handler?=null
    private var current:Choreographer.FrameCallback?=null
    private val gate=Any()

    private fun looper():Handler{
        handler?.let{return it}
        val thread=HandlerThread("Rixu-VSync",Process.THREAD_PRIORITY_DISPLAY)
        thread.start()
        worker=thread
        return Handler(thread.looper).also{handler=it}
    }
    fun start(independent:Boolean){
        val ticket=object:Choreographer.FrameCallback{
            override fun doFrame(frameTimeNanos:Long){
                synchronized(gate){
                    if(current!==this)return
                    Choreographer.getInstance().postFrameCallback(this)
                    tick(frameTimeNanos)
                }
            }
        }
        synchronized(gate){
            if(current!=null)return
            current=ticket
        }
        if(independent){
            looper().post{
                synchronized(gate){
                    if(current===ticket)Choreographer.getInstance().postFrameCallback(ticket)
                }
            }
        }else{
            check(Looper.myLooper()===Looper.getMainLooper())
            Choreographer.getInstance().postFrameCallback(ticket)
        }
    }
    fun stop(){
        // Invalidate the ticket immediately, including a callback already
        // posted to the worker. A stale callback will not re-register itself.
        synchronized(gate){current=null}
    }
    fun close(){
        stop()
        worker?.quitSafely()
        handler=null;worker=null
    }
}
