package com.yagay.common

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** Optional notification entry. No service, permission request, implicit privileged action or host identifiers. */
object CommonModuleNotification {
    data class Action(val title:String,val intent:PendingIntent,val icon:Int=android.R.drawable.ic_menu_manage)
    enum class Result { POSTED, PERMISSION_REQUIRED, BLOCKED, FAILED }
    @JvmStatic fun activityIntent(context:Context,intent:Intent,request:Int):PendingIntent {
        require(intent.component!=null)
        return PendingIntent.getActivity(context,request,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    @JvmStatic fun post(context:Context,channel:String,channelName:String,id:Int,icon:Int,title:String,
                        text:String,content:PendingIntent,actions:List<Action>):Result {
        require(channel.isNotBlank()&&channelName.isNotBlank()&&id!=0&&icon!=0&&actions.size<=3)
        if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            return Result.PERMISSION_REQUIRED
        return try {
            val manager=context.getSystemService(NotificationManager::class.java)?:return Result.FAILED
            if(!manager.areNotificationsEnabled())return Result.BLOCKED
            manager.createNotificationChannel(NotificationChannel(channel,channelName,NotificationManager.IMPORTANCE_LOW).apply{setShowBadge(false)})
            if(manager.getNotificationChannel(channel)?.importance==NotificationManager.IMPORTANCE_NONE)return Result.BLOCKED
            val builder=Notification.Builder(context,channel).setSmallIcon(icon).setContentTitle(title).setContentText(text)
                .setContentIntent(content).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true).setCategory(Notification.CATEGORY_STATUS)
            actions.forEach{builder.addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,it.icon),it.title,it.intent).build())}
            manager.notify(id,builder.build());Result.POSTED
        }catch(_:SecurityException){Result.PERMISSION_REQUIRED}catch(_:Exception){Result.FAILED}
    }
    @JvmStatic fun cancel(context:Context,id:Int){runCatching{context.getSystemService(NotificationManager::class.java)?.cancel(id)}}
}
