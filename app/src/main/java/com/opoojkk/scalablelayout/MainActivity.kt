package com.opoojkk.scalablelayout

import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var scalableLayout: ScalableLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 初始化ScalableLayout
        scalableLayout = findViewById(R.id.scalableLayout)

        // 设置控制按钮
        findViewById<Button>(R.id.resetButton).setOnClickListener {
            scalableLayout.reset()
            Toast.makeText(this, "已重置", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.zoomInButton).setOnClickListener {
            scalableLayout.zoomIn()
        }

        findViewById<Button>(R.id.zoomOutButton).setOnClickListener {
            scalableLayout.zoomOut()
        }

        // 测试按钮点击事件
        findViewById<Button>(R.id.testButton).setOnClickListener {
            Toast.makeText(this, "测试按钮被点击了！", Toast.LENGTH_SHORT).show()
            Log.d("MainActivity", "Test button clicked")
        }

        // 显示欢迎信息
        Toast.makeText(this, "使用双指缩放和单指拖拽试试吧！", Toast.LENGTH_LONG).show()
    }
}
