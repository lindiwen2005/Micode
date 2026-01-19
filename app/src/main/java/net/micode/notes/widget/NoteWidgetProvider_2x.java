/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.widget;

import android.appwidget.AppWidgetManager;
import android.content.Context;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.tool.ResourceParser;

/**
 * 2x2 规格桌面小部件提供者 (Widget Layer - Concrete Class)
 * <p>
 * 职责：
 * 1. 实现 2x2 尺寸 Widget 的具体配置。
 * 2. 提供对应的布局文件 ID 和背景资源 ID。
 * 3. 标识自身类型为 {@link Notes#TYPE_WIDGET_2X}。
 */
public class NoteWidgetProvider_2x extends NoteWidgetProvider {

    /**
     * 当 Widget 需要更新时调用 (例如添加时、定时更新时)
     * 直接委托给父类的通用更新逻辑处理。
     */
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        super.update(context, appWidgetManager, appWidgetIds);
    }

    /**
     * 提供 2x2 规格的布局文件
     */
    @Override
    protected int getLayoutId() {
        return R.layout.widget_2x;
    }

    /**
     * 提供 2x2 规格的背景资源
     * 调用 ResourceParser 获取对应颜色在 2x2 尺寸下的 Drawable ID。
     */
    @Override
    protected int getBgResourceId(int bgId) {
        return ResourceParser.WidgetBgResources.getWidget2xBgResource(bgId);
    }

    /**
     * 返回 Widget 类型标识
     */
    @Override
    protected int getWidgetType() {
        return Notes.TYPE_WIDGET_2X;
    }
}