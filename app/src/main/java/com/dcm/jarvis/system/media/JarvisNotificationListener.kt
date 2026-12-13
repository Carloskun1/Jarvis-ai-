package com.dcm.jarvis.system.media

import android.service.notification.NotificationListenerService

/**
 * No lee notificaciones: existe porque Android solo entrega las sesiones
 * multimedia activas de otras apps (`MediaSessionManager.getActiveSessions`)
 * a una app que tenga el permiso de «acceso a notificaciones».
 */
class JarvisNotificationListener : NotificationListenerService()
