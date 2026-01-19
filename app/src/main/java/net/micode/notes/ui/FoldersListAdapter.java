/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.content.Context;
import android.database.Cursor;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CursorAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.NoteColumns;

/**
 * 文件夹列表适配器 (UI Adapter Layer)
 * <p>
 * 职责：
 * 1. 将数据库中的文件夹数据适配到 ListView 或 Spinner 中显示。
 * 2. 主要用于“移动便签”功能中，供用户选择目标文件夹。
 * 3. 处理系统“根目录”的特殊显示名称（将 ID 为 0 的文件夹显示为 "桌面" 或 "上级文件夹"）。
 */
public class FoldersListAdapter extends CursorAdapter {

    // 数据库查询投影：只查询 ID 和 名称(Snippet)
    public static final String [] PROJECTION = {
            NoteColumns.ID,
            NoteColumns.SNIPPET
    };

    public static final int ID_COLUMN   = 0;
    public static final int NAME_COLUMN = 1;

    public FoldersListAdapter(Context context, Cursor c) {
        super(context, c);
    }

    /**
     * 创建新的视图项 (Inflate)
     * 当 ListView 没有可复用的 View 时调用此方法。
     */
    @Override
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        return new FolderListItem(context);
    }

    /**
     * 绑定数据到视图 (Bind)
     * 当 ListView 复用现有 View 时调用此方法，负责填充数据。
     */
    @Override
    public void bindView(View view, Context context, Cursor cursor) {
        if (view instanceof FolderListItem) {
            // 特殊逻辑处理：
            // 如果文件夹 ID 是 ROOT_FOLDER (0)，则显示为固定的本地化字符串（如"桌面"），而不是数据库里的原始名称。
            String folderName = (cursor.getLong(ID_COLUMN) == Notes.ID_ROOT_FOLDER) ? context
                    .getString(R.string.menu_move_parent_folder) : cursor.getString(NAME_COLUMN);

            ((FolderListItem) view).bind(folderName);
        }
    }

    /**
     * 获取指定位置文件夹的显示名称
     * 复用了 bindView 中的根目录判断逻辑。
     */
    public String getFolderName(Context context, int position) {
        Cursor cursor = (Cursor) getItem(position);
        return (cursor.getLong(ID_COLUMN) == Notes.ID_ROOT_FOLDER) ? context
                .getString(R.string.menu_move_parent_folder) : cursor.getString(NAME_COLUMN);
    }

    /**
     * 内部类：文件夹列表项视图
     * 继承自 LinearLayout，封装了布局的初始化和控件查找，相当于 ViewHolder 的变体。
     */
    private class FolderListItem extends LinearLayout {
        private TextView mName;

        public FolderListItem(Context context) {
            super(context);
            // 加载布局文件 folder_list_item.xml
            inflate(context, R.layout.folder_list_item, this);
            mName = (TextView) findViewById(R.id.tv_folder_name);
        }

        public void bind(String name) {
            mName.setText(name);
        }
    }

}