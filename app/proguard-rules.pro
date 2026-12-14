# TV맛집노트 ProGuard/R8 규칙 (release 빌드용)
# kotlinx.serialization 모델은 직렬화 이름을 유지한다.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.tvmatjip.android.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.tvmatjip.android.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
