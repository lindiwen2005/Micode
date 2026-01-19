/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.content.Context;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.Button;
import android.widget.PopupMenu;
import android.widget.PopupMenu.OnMenuItemClickListener;

import net.micode.notes.R;

/**
 * 下拉菜单包装器 (UI Component Wrapper)
 * <p>
 * 职责：
 * 1. 封装 {@link PopupMenu} 与 {@link Button} 的绑定逻辑。
 * 2. 简化 Activity 中的菜单创建代码。
 * 3. 实现“点击按钮 -> 弹出菜单”的自动化交互。
 */
public class DropdownMenu {
    private Button mButton;       // 触发菜单的按钮
    private PopupMenu mPopupMenu; // Android 原生的弹出菜单组件
    private Menu mMenu;           // 菜单的数据模型

    /**
     * 构造函数：初始化下拉菜单
     *
     * @param context 上下文
     * @param button  用于触发菜单的 UI 按钮
     * @param menuId  菜单资源 ID (R.menu.xxx)，用于填充菜单项
     */
    public DropdownMenu(Context context, Button button, int menuId) {
        mButton = button;
        // 设置按钮背景为下拉图标 (通常是一个向下的小箭头)
        mButton.setBackgroundResource(R.drawable.dropdown_icon);

        // 创建 PopupMenu 并将其锚定 (Anchor) 到按钮上
        mPopupMenu = new PopupMenu(context, mButton);
        mMenu = mPopupMenu.getMenu();

        // 解析 XML 菜单资源并填充到 PopupMenu 中
        mPopupMenu.getMenuInflater().inflate(menuId, mMenu);

        // 设置点击事件：点击按钮即显示菜单
        mButton.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                mPopupMenu.show();
            }
        });
    }

    /**
     * 设置菜单项点击监听器
     * 将监听器委托给内部的 PopupMenu 处理
     */
    public void setOnDropdownMenuItemClickListener(OnMenuItemClickListener listener) {
        if (mPopupMenu != null) {
            mPopupMenu.setOnMenuItemClickListener(listener);
        }
    }

    /**
     * 查找具体的菜单项
     * 常用于动态修改菜单项的标题或可见性
     *
     * @param id 菜单项 ID (R.id.xxx)
     * @return MenuItem 对象
     */
    public MenuItem findItem(int id) {
        return mMenu.findItem(id);
    }

    /**
     * 修改按钮显示的文本标题
     * (例如在切换文件夹后，按钮文字变为当前文件夹名称)
     */
    public void setTitle(CharSequence title) {
        mButton.setText(title);
    }
}