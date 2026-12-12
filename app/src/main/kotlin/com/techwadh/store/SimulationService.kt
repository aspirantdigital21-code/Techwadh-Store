package com.techwadh.store

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*

/** User-initiated ongoing simulation, stoppable from notification. No auto restart. */
class SimulationService:Service(){
    private var thread:HandlerThread?=null
    private var worker:Handler?=null
    private var last=0L
    private val tick=object:Runnable{
        override fun run(){
            val now=System.nanoTime()
            StudioRuntime.frame(if(last==0L)0L else now-last,true);last=now
            worker?.postDelayed(this,16)
        }
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        if(intent?.action=="STOP"){stopSelf();return START_NOT_STICKY}
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("simulation","Background simulation",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,1,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(this,2,Intent(this,SimulationService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notice=Notification.Builder(this,"simulation").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("TechWadh Studio")
            .setContentText("Simulation active · tap to return").setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null,"Stop",stop).build()).build()
        if(Build.VERSION.SDK_INT>=34)startForeground(41,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(41,notice)
        StudioRuntime.initialize(this,getSharedPreferences("studio",MODE_PRIVATE).getString("scene","recursive-squares")?:"recursive-squares")
        StudioRuntime.setBackground(true)
        if(thread==null){val t=HandlerThread("StudioBackground");t.start();thread=t;worker=Handler(t.looper);worker?.post(tick)}
        return START_NOT_STICKY
    }
    override fun onDestroy(){StudioRuntime.setBackground(false);worker?.removeCallbacksAndMessages(null);thread?.quitSafely();worker=null;thread=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}
