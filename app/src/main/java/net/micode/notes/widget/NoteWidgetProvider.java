/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.util.Log;
import android.widget.RemoteViews;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.tool.ResourceParser;
import net.micode.notes.ui.NoteEditActivity;
import net.micode.notes.ui.NotesListActivity;

/**
 * 桌面小部件提供者基类 (Widget Layer - Abstract Base)
 * <p>
 * 职责：
 * 1. 处理桌面 Widget 的生命周期回调 (更新、删除)。
 * 2. 负责查询数据库，获取 Widget 关联的便签内容。
 * 3. 构建 Widget 的 UI (RemoteViews) 并绑定点击事件。
 * <p>
 * 设计模式：
 * 采用模板方法模式。本类实现了通用的逻辑流程 (Query -> Build UI -> Update)，
 * 将具体的资源获取 (布局 ID、背景图 ID) 留给子类 {@link NoteWidgetProvider_2x} 和 {@link NoteWidgetProvider_4x} 实现。
 */
public abstract class NoteWidgetProvider extends AppWidgetProvider {

    // 数据库查询投影：仅查询渲染 Widget 所需的字段
    public static final String [] PROJECTION = new String [] {
            NoteColumns.ID,
            NoteColumns.BG_COLOR_ID,
            NoteColumns.SNIPPET
    };

    public static final int COLUMN_ID           = 0;
    public static final int COLUMN_BG_COLOR_ID  = 1;
    public static final int COLUMN_SNIPPET      = 2;

    private static final String TAG = "NoteWidgetProvider";

    /**
     * 当 Widget 被从桌面删除时调用
     * <p>
     * 逻辑：
     * 此时需要清理数据库中的关联关系。将对应便签的 WIDGET_ID 字段置为 INVALID，
     * 这样该便签就变成了普通便签，不再与已删除的 Widget 绑定。
     */
    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        ContentValues values = new ContentValues();
        values.put(NoteColumns.WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        for (int i = 0; i < appWidgetIds.length; i++) {
            context.getContentResolver().update(Notes.CONTENT_NOTE_URI,
                    values,
                    NoteColumns.WIDGET_ID + "=?",
                    new String[] { String.valueOf(appWidgetIds[i])});
        }
    }

    /**
     * 根据 Widget ID 查询对应的便签信息
     * 过滤掉回收站中的便签
     */
    private Cursor getNoteWidgetInfo(Context context, int widgetId) {
        return context.getContentResolver().query(Notes.CONTENT_NOTE_URI,
                PROJECTION,
                NoteColumns.WIDGET_ID + "=? AND " + NoteColumns.PARENT_ID + "<>?",
                new String[] { String.valueOf(widgetId), String.valueOf(Notes.ID_TRASH_FOLER) },
                null);
    }

    /**
     * 暴露给外部调用的更新方法 (默认非隐私模式)
     */
    protected void update(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        update(context, appWidgetManager, appWidgetIds, false);
    }

    /**
     * 核心更新逻辑
     *
     * @param context          上下文
     * @param appWidgetManager Widget 管理器
     * @param appWidgetIds     需要更新的 Widget ID 数组
     * @param privacyMode      是否为隐私模式 (隐私模式下隐藏具体内容)
     */
    private void update(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds,
                        boolean privacyMode) {
        for (int i = 0; i < appWidgetIds.length; i++) {
            if (appWidgetIds[i] != AppWidgetManager.INVALID_APPWIDGET_ID) {
                // 默认初始化：假设这是一个新 Widget，没有关联内容
                int bgId = ResourceParser.getDefaultBgId(context);
                String snippet = "";

                // 准备点击跳转 Intent：默认跳转到编辑页 (NoteEditActivity)
                Intent intent = new Intent(context, NoteEditActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra(Notes.INTENT_EXTRA_WIDGET_ID, appWidgetIds[i]);
                intent.putExtra(Notes.INTENT_EXTRA_WIDGET_TYPE, getWidgetType());

                // 查询数据库，看该 Widget 是否已绑定便签
                Cursor c = getNoteWidgetInfo(context, appWidgetIds[i]);
                if (c != null && c.moveToFirst()) {
                    if (c.getCount() > 1) {
                        Log.e(TAG, "Multiple message with same widget id:" + appWidgetIds[i]);
                        c.close();
                        return;
                    }
                    // 情况 A: 已绑定便签 -> 读取内容和背景色，Intent 设为 ACTION_VIEW (编辑模式)
                    snippet = c.getString(COLUMN_SNIPPET);
                    bgId = c.getInt(COLUMN_BG_COLOR_ID);
                    intent.putExtra(Intent.EXTRA_UID, c.getLong(COLUMN_ID));
                    intent.setAction(Intent.ACTION_VIEW);
                } else {
                    // 情况 B: 未绑定便签 -> 显示默认提示，Intent 设为 ACTION_INSERT_OR_EDIT (新建模式)
                    snippet = context.getResources().getString(R.string.widget_havenot_content);
                    intent.setAction(Intent.ACTION_INSERT_OR_EDIT);
                }

                if (c != null) {
                    c.close();
                }

                // 构建 RemoteViews (跨进程 UI 更新)
                RemoteViews rv = new RemoteViews(context.getPackageName(), getLayoutId());
                rv.setImageViewResource(R.id.widget_bg_image, getBgResourceId(bgId));
                intent.putExtra(Notes.INTENT_EXTRA_BACKGROUND_ID, bgId);

                // 生成 PendingIntent (点击事件)
                PendingIntent pendingIntent = null;
                if (privacyMode) {
                    // 隐私模式：显示占位符，点击跳转到列表页 (需要解锁)
                    rv.setTextViewText(R.id.widget_text,
                            context.getString(R.string.widget_under_visit_mode));
                    pendingIntent = PendingIntent.getActivity(context, appWidgetIds[i], new Intent(
                            context, NotesListActivity.class), PendingIntent.FLAG_UPDATE_CURRENT);
                } else {
                    // 正常模式：显示摘要，点击跳转到编辑页
                    rv.setTextViewText(R.id.widget_text, snippet);
                    pendingIntent = PendingIntent.getActivity(context, appWidgetIds[i], intent,
                            PendingIntent.FLAG_UPDATE_CURRENT);
                }

                // 绑定点击事件并提交更新
                rv.setOnClickPendingIntent(R.id.widget_text, pendingIntent);
                appWidgetManager.updateAppWidget(appWidgetIds[i], rv);
            }
        }
    }

    // --- 抽象方法：由子类根据 Widget 规格 (2x2, 4x4) 提供具体资源 ---

    /**
     * 获取背景资源 ID
     */
    protected abstract int getBgResourceId(int bgId);

    /**
     * 获取布局文件 ID
     */
    protected abstract int getLayoutId();

    /**
     * 获取 Widget 类型常量
     */
    protected abstract int getWidgetType();
}