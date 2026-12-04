# Shizuku：AIDL 与远程服务需要按名字反射查找，禁止混淆
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class com.yuqi.portal.core.IYqShell { *; }
-keep class com.yuqi.portal.core.IYqShell$* { *; }
-keep class com.yuqi.portal.service.ShizukuUserService { *; }

# MPAndroidChart：内部有反射取色/动画，保留公开 API 即可
-keep class com.github.mikephil.charting.** { *; }

# 门户 HTML / 机型库通过 assets 读取，不需要额外规则
-dontwarn rikka.shizuku.**
