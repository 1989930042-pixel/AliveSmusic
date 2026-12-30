-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class org.jaudiotagger.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class btm.m.auraplayer.rear.RearScreenShellService { *; }
-keep class btm.m.auraplayer.audio.usb.UsbAudioStream { *; }

# Media3SinkReleaseGuard 通过反射复位 media3 1.9.0 DefaultAudioSink 的静态泄漏计数（上游 issue #3338）。
# 只保留类名与这一个字段名，其余成员仍可正常混淆/优化。
-keep class androidx.media3.exoplayer.audio.DefaultAudioSink {
    static java.util.concurrent.atomic.AtomicInteger pendingReleaseCount;
}

# ColorOS 锁屏 lyricInfo：PlatformLyricsAccess 反射读取 legacy MediaMetadataCompat.Builder 的私有 bundle 字段
# 并复制整份平台 metadata Bundle；只保留该字段名与声明类名，其余成员照常混淆/优化。
-keep class androidx.media3.session.legacy.MediaMetadataCompat$Builder {
    android.os.Bundle bundle;
}
# 同包调用 Media3 会话内部入口（MediaSession.getImpl / MediaSessionImpl.getMediaSessionLegacyStub / MediaSessionLegacyStub.getSessionCompat）
-keep class androidx.media3.session.MediaSessionImpl {
    androidx.media3.session.MediaSessionLegacyStub getMediaSessionLegacyStub();
}
-keep class androidx.media3.session.MediaSessionLegacyStub {
    androidx.media3.session.legacy.MediaSessionCompat getSessionCompat();
}

# Desktop AWT/ImageIO/Swing references inside jaudiotagger unused on Android
-dontwarn java.awt.Graphics2D
-dontwarn java.awt.Image
-dontwarn java.awt.geom.AffineTransform
-dontwarn java.awt.image.BufferedImage
-dontwarn java.awt.image.ImageObserver
-dontwarn java.awt.image.RenderedImage
-dontwarn javax.imageio.ImageIO
-dontwarn javax.imageio.ImageWriter
-dontwarn javax.imageio.stream.ImageInputStream
-dontwarn javax.imageio.stream.ImageOutputStream
-dontwarn javax.swing.filechooser.FileFilter
-dontwarn sun.security.action.GetPropertyAction

# 实时 MSS 人声/伴奏分离：TFLite Java 层通过 JNI 绑定 native Interpreter/Delegate，
# GPU/NNAPI Delegate 还可能按类名反射加载。R8 不得重命名或裁剪这些入口。
-keep class org.tensorflow.lite.** { *; }
-keep class org.tensorflow.lite.gpu.** { *; }
-keep class org.tensorflow.lite.nnapi.** { *; }
-dontwarn org.tensorflow.lite.**


# 跨网一起听 WebRTC DataChannel：JNI 回调 NativeObserver / PeerConnectionFactory 会按类名查找
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
