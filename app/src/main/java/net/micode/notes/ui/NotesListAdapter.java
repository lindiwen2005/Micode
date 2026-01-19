/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.content.Context;
import android.database.Cursor;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CursorAdapter;

import net.micode.notes.data.Notes;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

/**
 * 便签列表适配器 (UI Adapter Layer)
 * <p>
 * 职责：
 * 1. 将数据库 Cursor 数据适配到 ListView 中显示。
 * 2. 管理列表项的视图创建 (newView) 和数据绑定 (bindView)。
 * 3. 实现自定义的“批量多选模式” (Choice Mode)，维护选中项的状态。
 * 4. 辅助计算选中的便签 ID 及关联的 Widget 信息，供批量操作使用。
 */
public class NotesListAdapter extends CursorAdapter {
    private static final String TAG = "NotesListAdapter";
    private Context mContext;

    // 记录选中项的 Map: Key=列表位置(Position), Value=是否选中
    // 使用 HashMap 而不是 SparseBooleanArray 可能是为了更方便地获取 values 集合
    private HashMap<Integer, Boolean> mSelectedIndex;

    // 当前列表中“便签”类型的总数 (不包含文件夹)
    private int mNotesCount;

    // 当前是否处于批量选择模式
    private boolean mChoiceMode;

    /**
     * 简单的内部类，用于存储关联 Widget 的信息
     * 当删除便签时，需要根据这些信息去更新桌面小部件
     */
    public static class AppWidgetAttribute {
        public int widgetId;
        public int widgetType;
    };

    public NotesListAdapter(Context context) {
        super(context, null);
        mSelectedIndex = new HashMap<Integer, Boolean>();
        mContext = context;
        mNotesCount = 0;
    }

    /**
     * 创建新的列表项视图
     * 当 ListView 需要展示新项且没有可复用的 View 时调用。
     * 这里返回的是自定义视图 {@link NotesListItem}。
     */
    @Override
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        return new NotesListItem(context);
    }

    /**
     * 绑定数据到视图
     * 当 ListView 复用现有 View 时调用。
     *
     * @param view    由 newView 创建的 NotesListItem
     * @param context 上下文
     * @param cursor  指向当前数据行的游标
     */
    @Override
    public void bindView(View view, Context context, Cursor cursor) {
        if (view instanceof NotesListItem) {
            // 将 Cursor 数据转换为强类型对象 NoteItemData
            NoteItemData itemData = new NoteItemData(context, cursor);

            // 调用自定义 View 的 bind 方法进行渲染
            // 传入 mChoiceMode 决定是否显示复选框
            // 传入 isSelectedItem 决定复选框是否被勾选
            ((NotesListItem) view).bind(context, itemData, mChoiceMode,
                    isSelectedItem(cursor.getPosition()));
        }
    }

    /**
     * 设置指定位置的选中状态
     */
    public void setCheckedItem(final int position, final boolean checked) {
        mSelectedIndex.put(position, checked);
        notifyDataSetChanged(); // 刷新 UI 以显示勾选框变化
    }

    public boolean isInChoiceMode() {
        return mChoiceMode;
    }

    /**
     * 切换普通模式/多选模式
     * 每次切换模式时，都会清空当前的选中状态
     */
    public void setChoiceMode(boolean mode) {
        mSelectedIndex.clear();
        mChoiceMode = mode;
    }

    /**
     * 全选/全不选逻辑
     * <p>
     * 关键逻辑：
     * 遍历 Cursor，只选中类型为 {@link Notes#TYPE_NOTE} 的项。
     * 系统文件夹或普通文件夹不会被“全选”操作选中。
     */
    public void selectAll(boolean checked) {
        Cursor cursor = getCursor();
        for (int i = 0; i < getCount(); i++) {
            if (cursor.moveToPosition(i)) {
                // 仅选中“便签”类型，忽略“文件夹”
                if (NoteItemData.getNoteType(cursor) == Notes.TYPE_NOTE) {
                    setCheckedItem(i, checked);
                }
            }
        }
    }

    /**
     * 获取所有被选中的便签的数据库 ID 集合
     * 用于批量删除或移动操作。
     */
    public HashSet<Long> getSelectedItemIds() {
        HashSet<Long> itemSet = new HashSet<Long>();
        for (Integer position : mSelectedIndex.keySet()) {
            if (mSelectedIndex.get(position) == true) {
                // getItemId 是 CursorAdapter 的方法，返回当前位置 Cursor 的 _id 列
                Long id = getItemId(position);
                if (id == Notes.ID_ROOT_FOLDER) {
                    Log.d(TAG, "Wrong item id, should not happen");
                } else {
                    itemSet.add(id);
                }
            }
        }

        return itemSet;
    }

    /**
     * 获取所有被选中便签关联的 Widget 信息
     * <p>
     * 场景：
     * 用户在列表中删除了一个便签，如果这个便签在桌面上有对应的小部件，
     * 我们需要获取这些 Widget 的 ID，以便发送广播通知桌面移除或更新它们。
     */
    public HashSet<AppWidgetAttribute> getSelectedWidget() {
        HashSet<AppWidgetAttribute> itemSet = new HashSet<AppWidgetAttribute>();
        for (Integer position : mSelectedIndex.keySet()) {
            if (mSelectedIndex.get(position) == true) {
                Cursor c = (Cursor) getItem(position);
                if (c != null) {
                    AppWidgetAttribute widget = new AppWidgetAttribute();
                    NoteItemData item = new NoteItemData(mContext, c);
                    widget.widgetId = item.getWidgetId();
                    widget.widgetType = item.getWidgetType();
                    itemSet.add(widget);
                    // 注意：这里不要关闭 Cursor，因为它是由 Adapter 管理的
                } else {
                    Log.e(TAG, "Invalid cursor");
                    return null;
                }
            }
        }
        return itemSet;
    }

    /**
     * 获取当前选中的项目数量
     */
    public int getSelectedCount() {
        Collection<Boolean> values = mSelectedIndex.values();
        if (null == values) {
            return 0;
        }
        Iterator<Boolean> iter = values.iterator();
        int count = 0;
        while (iter.hasNext()) {
            if (true == iter.next()) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断是否已全选
     * 对比选中数量和计算出的 mNotesCount (便签总数)
     */
    public boolean isAllSelected() {
        int checkedCount = getSelectedCount();
        return (checkedCount != 0 && checkedCount == mNotesCount);
    }

    /**
     * 检查指定位置是否被选中
     */
    public boolean isSelectedItem(final int position) {
        if (null == mSelectedIndex.get(position)) {
            return false;
        }
        return mSelectedIndex.get(position);
    }

    // 当底层数据改变时触发
    @Override
    protected void onContentChanged() {
        super.onContentChanged();
        calcNotesCount();
    }

    // 当 Cursor 替换时触发
    @Override
    public void changeCursor(Cursor cursor) {
        super.changeCursor(cursor);
        calcNotesCount();
    }

    /**
     * 计算当前列表中实际“便签”的数量
     * <p>
     * 原因：
     * Cursor 中可能包含“文件夹”和“便签”两种类型的数据。
     * 在全选逻辑中，我们只关心便签，所以需要单独统计便签的数量，
     * 这里的 mNotesCount 将用于 {@link #isAllSelected()} 的判断。
     */
    private void calcNotesCount() {
        mNotesCount = 0;
        for (int i = 0; i < getCount(); i++) {
            Cursor c = (Cursor) getItem(i);
            if (c != null) {
                if (NoteItemData.getNoteType(c) == Notes.TYPE_NOTE) {
                    mNotesCount++;
                }
            } else {
                Log.e(TAG, "Invalid cursor");
                return;
            }
        }
    }
}