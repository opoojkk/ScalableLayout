# ScalableLayout - 可缩放的ViewGroup

一个支持多点触控缩放、单指平移和子View事件处理的Android自定义ViewGroup。

## 功能特性

### 🎯 核心功能
- **两指缩放**: 支持两指手势进行缩放，缩放中心为两指中心点
- **单指平移**: 当内容放大后，支持单指拖拽移动显示区域
- **子View缩放**: 所有子View会跟随父容器一起缩放
- **事件冲突处理**: 智能处理子View点击事件和父View缩放的冲突

### 🛠️ 技术特性
- 缩放范围: 0.5x - 3.0x
- 边界限制: 自动限制平移范围，防止内容移出可视区域
- 事件分发: 优先让子View处理事件，必要时拦截处理
- 程序化控制: 支持代码控制缩放和平移

## 使用方法

### 1. 在XML中使用

```xml
<com.opoojkk.scalablelayout.ScalableLayout
    android:id="@+id/scalableLayout"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#f0f0f0">

    <!-- 添加你的子View -->
    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="可缩放的内容"
        android:background="#4CAF50"
        android:padding="16dp" />

    <Button
        android:id="@+id/testButton"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="测试按钮" />

</com.opoojkk.scalablelayout.ScalableLayout>
```

### 2. 在代码中控制

```kotlin
// 获取ScalableLayout实例
val scalableLayout = findViewById<ScalableLayout>(R.id.scalableLayout)

// 重置缩放和平移
scalableLayout.resetTransform()

// 程序化缩放
scalableLayout.setScale(2.0f) // 缩放到2倍
scalableLayout.zoomIn()       // 放大
scalableLayout.zoomOut()     // 缩小

// 获取当前缩放比例
val currentScale = scalableLayout.getCurrentScale()
```

## 手势操作

### 两指缩放
- 两指捏合: 缩小
- 两指分开: 放大
- 缩放中心: 两指中心点

### 单指平移
- 当缩放比例 > 1.0 时，可以单指拖拽移动显示区域
- 自动限制在边界内，防止内容移出屏幕

### 子View交互
- 子View的点击、长按等事件正常工作
- 智能处理事件冲突，优先让子View处理事件

## 注意事项

1. **性能优化**: 大量子View时可能影响性能，建议合理控制子View数量
2. **内存管理**: 缩放时会重新计算子View的变换矩阵
3. **事件处理**: 子View的事件处理优先级高于父View的平移操作

## 示例项目

查看 `MainActivity.kt` 和 `activity_main.xml` 了解完整的使用示例。

## 技术实现

- 继承自 `FrameLayout`
- 使用 `ScaleGestureDetector` 处理多点触控缩放
- 自定义 `onInterceptTouchEvent` 和 `dispatchTouchEvent` 处理事件冲突
- 使用 `Matrix` 和 `setScaleX/Y` 实现子View缩放

