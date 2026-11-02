# ===== ML Kit（离线中文文字识别）=====
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**

# ===== ONNX Runtime（可选 PP-OCRv6 端上模型）=====
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# 保留注解与泛型签名，供反射/序列化使用
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
