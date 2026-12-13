package com.techwadh.store

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/** One explicit user-started export at a time; no Activity or UI references retained. */
object ExportJobs{
    data class Job(val request:SceneExporter.Request,val cancel:AtomicBoolean=AtomicBoolean(false))
    data class Status(val active:Boolean=false,val percent:Int=0,val message:String="No export running",val result:SceneExporter.Result?=null)
    @Volatile var status=Status()
        private set
    @Volatile private var job:Job?=null
    @Synchronized fun submit(ctx:Context,request:SceneExporter.Request){
        check(job==null){"Export already active"}
        val j=Job(request);job=j;status=Status(true,0,"Preparing export");StudioRuntime.setExporting(true)
        try{ctx.startForegroundService(Intent(ctx,ExportService::class.java))}catch(e:Exception){finish(j,null,e.message?:"Cannot start export");throw e}
    }
    @Synchronized fun current()=job
    @Synchronized fun progress(j:Job,p:Int){if(job===j)status=Status(true,p,if(j.cancel.get())"Cancelling" else if(p<82)"Rendering video" else if(p<92)"Encoding audio" else "Validating and saving")}
    @Synchronized fun cancel(){job?.cancel?.set(true);if(job!=null)status=status.copy(message="Cancelling")}
    @Synchronized fun finish(j:Job,result:SceneExporter.Result?,error:String?){
        if(job===j){job=null;StudioRuntime.setExporting(false);status=Status(false,if(result!=null)100 else 0,if(result!=null)"MP4 saved" else error?:"Export failed",result)}
    }
}
class ExportService:Service(){
    private var worker:Thread?=null
    private var active:ExportJobs.Job?=null
    private val main=Handler(Looper.getMainLooper())
    private val manager get()=getSystemService(NotificationManager::class.java)
    private fun openApp()=PendingIntent.getActivity(this,120,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun notice(p:Int):Notification{
        val stop=PendingIntent.getService(this,121,Intent(this,ExportService::class.java).setAction("CANCEL"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this,"studio-export").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("TechWadh video export")
            .setContentText(ExportJobs.status.message+" · "+p+"%").setProgress(100,p,false).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(openApp()).addAction(Notification.Action.Builder(null,"Cancel",stop).build()).build()
    }
    @android.annotation.SuppressLint("MissingPermission")
    private fun notifySafe(id:Int,n:Notification){if(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)manager.notify(id,n)}
    override fun onBind(intent:Intent?):android.os.IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        if(intent?.action=="CANCEL"){ExportJobs.cancel();if(worker==null)stopSelf();return START_NOT_STICKY}
        if(worker!=null)return START_NOT_STICKY
        val j=ExportJobs.current()?:run{stopSelf();return START_NOT_STICKY}
        active=j
        manager.createNotificationChannel(NotificationChannel("studio-export","Video export",NotificationManager.IMPORTANCE_LOW))
        try{
            if(Build.VERSION.SDK_INT>=35)startForeground(42,notice(0),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
            else if(Build.VERSION.SDK_INT>=29)startForeground(42,notice(0),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(42,notice(0))
        }catch(e:Exception){active=null;ExportJobs.finish(j,null,e.message?:"Foreground service unavailable");stopSelf();return START_NOT_STICKY}
        val lock=getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TechWadh:Export")
        worker=Thread({
            var lastNotice=-1
            val result=runCatching{
                lock.acquire(6L*60*60*1000)
                // Only abandoned private encoder temporaries; never published videos or saved takes.
                cacheDir.listFiles()?.filter{it.name.startsWith("scene-export-")||it.name.startsWith("scene-audio-")||it.name.startsWith("scene-av-")}?.forEach{it.delete()}
                SceneExporter.run(applicationContext,j.request,j.cancel){p->ExportJobs.progress(j,p);if(p!=lastNotice){lastNotice=p;main.post{if(active===j)notifySafe(42,notice(p))}}}
            }
            if(lock.isHeld)lock.release()
            main.post{
                ExportJobs.finish(j,result.getOrNull(),if(j.cancel.get())"Export cancelled" else result.exceptionOrNull()?.message)
                val message=ExportJobs.status.message
                val n=Notification.Builder(this,"studio-export").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(message).setContentText(result.getOrNull()?.name?:"Open studio for details").setAutoCancel(true).setContentIntent(openApp()).build()
                active=null;worker=null;stopForeground(STOP_FOREGROUND_REMOVE);notifySafe(43,n);stopSelf()
            }
        },"StudioExportService").apply{start()}
        return START_NOT_STICKY
    }
    override fun onTimeout(startId:Int,fgsType:Int){ExportJobs.cancel();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()}
    override fun onDestroy(){if(active!=null)ExportJobs.cancel();super.onDestroy()}
}
