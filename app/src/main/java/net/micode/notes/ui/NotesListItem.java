/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.content.Context;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.tool.DataUtils;
import net.micode.notes.tool.ResourceParser.NoteItemBgResources;

/**
 * 便签列表项视图 (UI Component)
 * <p>
 * 职责：
 * 1. 定义列表页中单个条目 (Item) 的 UI 结构。
 * 2. 负责将 {@link NoteItemData} 数据绑定到具体的 UI 控件上。
 * 3. 根据条目类型（文件夹、便签、通话记录）动态调整显示内容和图标。
 * 4. 根据条目在列表中的位置（首项、末项、单项）动态设置背景资源，实现分组圆角效果。
 */
public class NotesListItem extends LinearLayout {
    private ImageView mAlert;      // 闹钟图标 / 通话记录图标
    private TextView mTitle;       // 标题 / 摘要
    private TextView mTime;        // 修改时间
    private TextView mCallName;    // 联系人名称 (仅通话记录便签显示)
    private NoteItemData mItemData;
    private CheckBox mCheckBox;    // 批量选择模式下的复选框

    public NotesListItem(Context context) {
        super(context);
        // 加载布局资源 R.layout.note_item
        inflate(context, R.layout.note_item, this);
        mAlert = (ImageView) findViewById(R.id.iv_alert_icon);
        mTitle = (TextView) findViewById(R.id.tv_title);
        mTime = (TextView) findViewById(R.id.tv_time);
        mCallName = (TextView) findViewById(R.id.tv_name);
        mCheckBox = (CheckBox) findViewById(android.R.id.checkbox);
    }

    /**
     * 将数据绑定到视图 (Data Binding)
     *
     * @param context    上下文
     * @param data       数据对象
     * @param choiceMode 是否处于批量选择模式
     * @param checked    当前项是否被选中
     */
    public void bind(Context context, NoteItemData data, boolean choiceMode, boolean checked) {
        // 1. 处理复选框的显示逻辑
        // 只有在“多选模式”且当前项是“便签”时才显示复选框（文件夹不能被批量操作）
        if (choiceMode && data.getType() == Notes.TYPE_NOTE) {
            mCheckBox.setVisibility(View.VISIBLE);
            mCheckBox.setChecked(checked);
        } else {
            mCheckBox.setVisibility(View.GONE);
        }

        mItemData = data;

        // 2. 根据数据类型分发渲染逻辑

        // Case A: 通话记录文件夹 (系统预置)
        if (data.getId() == Notes.ID_CALL_RECORD_FOLDER) {
            mCallName.setVisibility(View.GONE);
            mAlert.setVisibility(View.VISIBLE);
            mTitle.setTextAppearance(context, R.style.TextAppearancePrimaryItem);
            mTitle.setText(context.getString(R.string.call_record_folder_name)
                    + context.getString(R.string.format_folder_files_count, data.getNotesCount()));
            mAlert.setImageResource(R.drawable.call_record);
        }
        // Case B: 通话记录便签 (位于通话记录文件夹内)
        else if (data.getParentId() == Notes.ID_CALL_RECORD_FOLDER) {
            mCallName.setVisibility(View.VISIBLE);
            mCallName.setText(data.getCallName()); // 显示联系人
            mTitle.setTextAppearance(context,R.style.TextAppearanceSecondaryItem);
            mTitle.setText(DataUtils.getFormattedSnippet(data.getSnippet())); // 显示号码或摘要
            if (data.hasAlert()) {
                mAlert.setImageResource(R.drawable.clock);
                mAlert.setVisibility(View.VISIBLE);
            } else {
                mAlert.setVisibility(View.GONE);
            }
        }
        // Case C: 普通便签或自定义文件夹
        else {
            mCallName.setVisibility(View.GONE);
            mTitle.setTextAppearance(context, R.style.TextAppearancePrimaryItem);

            if (data.getType() == Notes.TYPE_FOLDER) {
                // 普通文件夹：显示名称 + 包含数量
                mTitle.setText(data.getSnippet()
                        + context.getString(R.string.format_folder_files_count,
                        data.getNotesCount()));
                mAlert.setVisibility(View.GONE);
            } else {
                // 普通便签：显示摘要
                mTitle.setText(DataUtils.getFormattedSnippet(data.getSnippet()));
                if (data.hasAlert()) {
                    mAlert.setImageResource(R.drawable.clock);
                    mAlert.setVisibility(View.VISIBLE);
                } else {
                    mAlert.setVisibility(View.GONE);
                }
            }
        }

        // 设置相对时间显示 (例如 "刚刚", "昨天")
        mTime.setText(DateUtils.getRelativeTimeSpanString(data.getModifiedDate()));

        // 设置动态背景
        setBackground(data);
    }

    /**
     * 设置背景资源
     * <p>
     * 逻辑说明：
     * 为了实现类似 iOS 列表的分组圆角效果，根据 Item 在列表中的位置选择不同的背景图：
     * - Single: 唯一一项 (四个角都是圆角)
     * - First: 第一项 (顶部圆角)
     * - Last: 最后一项 (底部圆角)
     * - Normal: 中间项 (无圆角)
     */
    private void setBackground(NoteItemData data) {
        int id = data.getBgColorId();
        if (data.getType() == Notes.TYPE_NOTE) {
            // isOneFollowingFolder: 它是紧跟在文件夹后的第一条便签，且后面没有其他便签了 -> 视为 Single
            if (data.isSingle() || data.isOneFollowingFolder()) {
                setBackgroundResource(NoteItemBgResources.getNoteBgSingleRes(id));
            } else if (data.isLast()) {
                setBackgroundResource(NoteItemBgResources.getNoteBgLastRes(id));
            } else if (data.isFirst() || data.isMultiFollowingFolder()) {
                // isMultiFollowingFolder: 它是紧跟在文件夹后的第一条便签，但后面还有便签 -> 视为 First
                setBackgroundResource(NoteItemBgResources.getNoteBgFirstRes(id));
            } else {
                setBackgroundResource(NoteItemBgResources.getNoteBgNormalRes(id));
            }
        } else {
            // 文件夹使用统一的固定背景
            setBackgroundResource(NoteItemBgResources.getFolderBgRes());
        }
    }

    public NoteItemData getItemData() {
        return mItemData;
    }
}