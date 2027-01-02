# 掌上唐师 R8 混淆 / 压缩规则（release 构建）
#
# 说明：
# - 项目未使用 Gson / kotlinx.serialization 等依赖反射的库，JSON 全部手写解析；
# - 代码里的反射（Api36.kt / ThemeRecolor.kt）只针对系统框架类（Notification.Builder、
#   ColorStateList、GradientDrawable 等），这些类不参与混淆，无需 keep；
# - Activity / Receiver / Service 等组件由 Manifest 引用，R8 自动保留；
# - 这里只补 R8 对缺失可选类常报的 dontwarn，避免第三方库引用不存在的类导致失败。

# Compose / AndroidX 可选依赖（未引入时 R8 会告警）
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**

# 保留 Kotlin Metadata，崩溃栈还原可读性更好
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, KotlinMetadata
