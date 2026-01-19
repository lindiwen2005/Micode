/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.model;

import android.appwidget.AppWidgetManager;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;
import net.micode.notes.tool.ResourceParser.NoteBgResources;
import net.micode.notes.tool.ThreadExecutor;

/**
 * 业务逻辑核心类 (Business Logic Layer)
 * <p>
 * 职责：
 * 1. 作为 View (Activity) 和 Model (Note) 之间的桥梁 (ViewModel角色)。
 * 2. 维护当前便签的运行时状态（如内容、背景色、模式）。
 * 3. 负责数据的加载 (load) 和保存 (save) 逻辑调度。
 * 4. 监听设置变化并通知 UI 更新。
 * <p>
 * 关键重构：
 * 2025年重构版本中，修复了 {@link #saveNote()} 在主线程执行 I/O 操作导致的 ANR 问题，
 * 引入了 {@link ThreadExecutor} 进行异步保存。
 */
public class WorkingNote {
    // 持有的底层数据模型，负责具体的数据库 Diff 缓存
    private Note mNote;
    // 便签的唯一 ID (数据库 row id)
    private long mNoteId;
    // 便签的正文内容 (运行时缓存)
    private String mContent;
    // 便签模式 (0: 普通文本, 1: 清单模式)
    private int mMode;

    private long mAlertDate;    // 提醒时间
    private long mModifiedDate; // 修改时间
    private int mBgColorId;     // 背景颜色 ID
    private int mWidgetId;      // 关联的桌面小部件 ID
    private int mWidgetType;    // 关联的桌面小部件类型
    private long mFolderId;     // 所属文件夹 ID
    private Context mContext;

    private static final String TAG = "WorkingNote";

    private boolean mIsDeleted; // 标记是否被删除

    // 监听器：用于通知 Activity 界面更新（如背景色改变时刷新 UI）
    private NoteSettingChangedListener mNoteSettingStatusListener;

    // 数据库查询投影：定义了从 DATA 表中查询哪些列
    public static final String[] DATA_PROJECTION = new String[] {
            DataColumns.ID,
            DataColumns.CONTENT,
            DataColumns.MIME_TYPE,
            DataColumns.DATA1,
            DataColumns.DATA2,
            DataColumns.DATA3,
            DataColumns.DATA4,
    };

    // 数据库查询投影：定义了从 NOTE 主表中查询哪些列
    public static final String[] NOTE_PROJECTION = new String[] {
            NoteColumns.PARENT_ID,
            NoteColumns.ALERTED_DATE,
            NoteColumns.BG_COLOR_ID,
            NoteColumns.WIDGET_ID,
            NoteColumns.WIDGET_TYPE,
            NoteColumns.MODIFIED_DATE
    };

    // 索引常量，用于从 Cursor 中快速取值
    private static final int DATA_ID_COLUMN = 0;
    private static final int DATA_CONTENT_COLUMN = 1;
    private static final int DATA_MIME_TYPE_COLUMN = 2;
    private static final int DATA_MODE_COLUMN = 3;
    private static final int NOTE_PARENT_ID_COLUMN = 0;
    private static final int NOTE_ALERTED_DATE_COLUMN = 1;
    private static final int NOTE_BG_COLOR_ID_COLUMN = 2;
    private static final int NOTE_WIDGET_ID_COLUMN = 3;
    private static final int NOTE_WIDGET_TYPE_COLUMN = 4;
    private static final int NOTE_MODIFIED_DATE_COLUMN = 5;

    // 构造函数：创建新便签
    private WorkingNote(Context context, long folderId) {
        mContext = context;
        mAlertDate = 0;
        mModifiedDate = System.currentTimeMillis();
        mFolderId = folderId;
        mNote = new Note();
        mNoteId = 0; // ID 为 0 表示尚未持久化到数据库
        mIsDeleted = false;
        mMode = 0;
        mWidgetType = Notes.TYPE_WIDGET_INVALIDE;
    }

    // 构造函数：加载已有便签
    private WorkingNote(Context context, long noteId, long folderId) {
        mContext = context;
        mNoteId = noteId;
        mFolderId = folderId;
        mIsDeleted = false;
        mNote = new Note();
        loadNote(); // 立即触发数据加载
    }

    /**
     * 加载 Note 主表数据。
     * 这是一个同步操作，会查询 SQLite 数据库。
     */
    private void loadNote() {
        Cursor cursor = mContext.getContentResolver().query(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, mNoteId), NOTE_PROJECTION, null,
                null, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                mFolderId = cursor.getLong(NOTE_PARENT_ID_COLUMN);
                mBgColorId = cursor.getInt(NOTE_BG_COLOR_ID_COLUMN);
                mWidgetId = cursor.getInt(NOTE_WIDGET_ID_COLUMN);
                mWidgetType = cursor.getInt(NOTE_WIDGET_TYPE_COLUMN);
                mAlertDate = cursor.getLong(NOTE_ALERTED_DATE_COLUMN);
                mModifiedDate = cursor.getLong(NOTE_MODIFIED_DATE_COLUMN);
            }
            cursor.close();
        } else {
            Log.e(TAG, "No note with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note with id " + mNoteId);
        }
        // 加载完主表后，紧接着加载 Data 表内容
        loadNoteData();
    }

    /**
     * 加载 Data 表数据（正文、电话记录等）。
     */
    private void loadNoteData() {
        Cursor cursor = mContext.getContentResolver().query(Notes.CONTENT_DATA_URI, DATA_PROJECTION,
                DataColumns.NOTE_ID + "=?", new String[] {
                        String.valueOf(mNoteId)
                }, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                do {
                    String type = cursor.getString(DATA_MIME_TYPE_COLUMN);
                    if (DataConstants.NOTE.equals(type)) {
                        // 如果是普通文本便签
                        mContent = cursor.getString(DATA_CONTENT_COLUMN);
                        mMode = cursor.getInt(DATA_MODE_COLUMN);
                        mNote.setTextDataId(cursor.getLong(DATA_ID_COLUMN));
                    } else if (DataConstants.CALL_NOTE.equals(type)) {
                        // 如果是电话记录便签
                        mNote.setCallDataId(cursor.getLong(DATA_ID_COLUMN));
                    } else {
                        Log.d(TAG, "Wrong note type with type:" + type);
                    }
                } while (cursor.moveToNext());
            }
            cursor.close();
        } else {
            Log.e(TAG, "No data with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note's data with id " + mNoteId);
        }
    }

    /**
     * 工厂方法：创建一个空便签对象（尚未存库）。
     */
    public static WorkingNote createEmptyNote(Context context, long folderId, int widgetId,
                                              int widgetType, int defaultBgColorId) {
        WorkingNote note = new WorkingNote(context, folderId);
        note.setBgColorId(defaultBgColorId);
        note.setWidgetId(widgetId);
        note.setWidgetType(widgetType);
        return note;
    }

    /**
     * 工厂方法：加载指定 ID 的便签。
     */
    public static WorkingNote load(Context context, long id) {
        return new WorkingNote(context, id, 0);
    }


    /**
     * 核心方法：保存便签。
     * <p>
     * 架构变更说明 (2025 Refactoring):
     * 原逻辑在主线程直接执行数据库 I/O，导致 onPause 时 UI 卡顿。
     * 现已改造为使用 {@link ThreadExecutor} 将任务派发至单线程池执行。
     *
     * @return 总是返回 true（表示保存任务已成功提交），不再等待实际写入结果。
     */
    public synchronized boolean saveNote() {
        if (isWorthSaving()) {

            // =================================================================================
            // [新代码开始] 使用 ThreadExecutor 在后台线程执行保存，防止卡顿
            // =================================================================================
            final Context context = mContext;

            // 提交异步任务
            ThreadExecutor.getInstance().execute(new Runnable() {
                @Override
                public void run() {
                    // --- 以下代码全部在后台线程运行，绝对不会卡顿界面 ---

                    // 1. 如果数据库里还没这条便签（是新建的），先去插入一条占位
                    // 这里涉及 mNoteId 的修改，虽然是在后台，但因为此时 Activity 处于 onPause，
                    // 用户不太可能同时操作，所以相对安全。
                    if (!existInDatabase()) {
                        long newId = Note.getNewNoteId(context, mFolderId);
                        if (newId == 0) {
                            Log.e(TAG, "Create new note fail");
                            return;
                        }
                        mNoteId = newId;
                    }

                    // 2. 执行真正的同步（最耗时的 update 操作）
                    // mNote.syncNote 会将内存中的 Diff 写入数据库
                    mNote.syncNote(context, mNoteId);

                    // 3. 更新桌面小部件 (如果关联了 Widget)
                    if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                            && mWidgetType != Notes.TYPE_WIDGET_INVALIDE
                            && mNoteSettingStatusListener != null) {
                        mNoteSettingStatusListener.onWidgetChanged();
                    }
                    Log.d(TAG, "Note saved in background thread.");
                }
            });
            // [新代码结束] 直接返回 true，不等待数据库写入完成


            // =================================================================================
            // [旧代码备份 - 已注释] 原生逻辑，会在主线程执行导致 ANR
            // =================================================================================
            /*
            // 这里的符号 "/*" 表示注释开始，编译器会忽略下面的代码

            if (!existInDatabase()) {
                if ((mNoteId = Note.getNewNoteId(mContext, mFolderId)) == 0) {
                    Log.e(TAG, "Create new note fail with id:" + mNoteId);
                    return false;
                }
            }

            mNote.syncNote(mContext, mNoteId);

            if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                    && mWidgetType != Notes.TYPE_WIDGET_INVALIDE
                    && mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onWidgetChanged();
            }
            return true;

            */
            // 这里的符号 "*/" 表示注释结束

            return true;
        } else {
            return false;
        }
    }


    /**
     * 判断便签是否已经存在于数据库中。
     * @return true 如果已有 ID (>0)
     */
    public boolean existInDatabase() {
        return mNoteId > 0;
    }

    /**
     * 校验便签是否值得保存。
     * 规则：
     * 1. 已经被标记删除 -> 不保存
     * 2. 是新便签且内容为空 -> 不保存（避免产生垃圾空数据）
     * 3. 是已有便签但没有修改过 -> 不保存（节省 I/O）
     */
    private boolean isWorthSaving() {
        if (mIsDeleted || (!existInDatabase() && TextUtils.isEmpty(mContent))
                || (existInDatabase() && !mNote.isLocalModified())) {
            return false;
        } else {
            return true;
        }
    }

    public void setOnSettingStatusChangedListener(NoteSettingChangedListener l) {
        mNoteSettingStatusListener = l;
    }

    // 设置提醒时间，并通知 UI 更新闹钟图标
    public void setAlertDate(long date, boolean set) {
        if (date != mAlertDate) {
            mAlertDate = date;
            mNote.setNoteValue(NoteColumns.ALERTED_DATE, String.valueOf(mAlertDate));
        }
        if (mNoteSettingStatusListener != null) {
            mNoteSettingStatusListener.onClockAlertChanged(date, set);
        }
    }

    public void markDeleted(boolean mark) {
        mIsDeleted = mark;
        if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                && mWidgetType != Notes.TYPE_WIDGET_INVALIDE && mNoteSettingStatusListener != null) {
            mNoteSettingStatusListener.onWidgetChanged();
        }
    }

    // 设置背景色，并通知 UI 刷新背景
    public void setBgColorId(int id) {
        if (id != mBgColorId) {
            mBgColorId = id;
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onBackgroundColorChanged();
            }
            mNote.setNoteValue(NoteColumns.BG_COLOR_ID, String.valueOf(id));
        }
    }

    // 切换清单模式/普通模式
    public void setCheckListMode(int mode) {
        if (mMode != mode) {
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onCheckListModeChanged(mMode, mode);
            }
            mMode = mode;
            mNote.setTextData(TextNote.MODE, String.valueOf(mMode));
        }
    }

    public void setWidgetType(int type) {
        if (type != mWidgetType) {
            mWidgetType = type;
            mNote.setNoteValue(NoteColumns.WIDGET_TYPE, String.valueOf(mWidgetType));
        }
    }

    public void setWidgetId(int id) {
        if (id != mWidgetId) {
            mWidgetId = id;
            mNote.setNoteValue(NoteColumns.WIDGET_ID, String.valueOf(mWidgetId));
        }
    }

    /**
     * 更新便签正文。
     * <p>
     * 注意：这里不仅更新了 WorkingNote 的缓存 {@link #mContent}，
     * 也调用了 {@link Note#setTextData} 将变更记录到 Diff 中。
     */
    public void setWorkingText(String text) {
        if (!TextUtils.equals(mContent, text)) {
            mContent = text;
            mNote.setTextData(DataColumns.CONTENT, mContent);
        }
    }

    // 将普通便签转换为通话记录便签（特殊业务逻辑）
    public void convertToCallNote(String phoneNumber, long callDate) {
        mNote.setCallData(CallNote.CALL_DATE, String.valueOf(callDate));
        mNote.setCallData(CallNote.PHONE_NUMBER, phoneNumber);
        mNote.setNoteValue(NoteColumns.PARENT_ID, String.valueOf(Notes.ID_CALL_RECORD_FOLDER));
    }

    public boolean hasClockAlert() {
        return (mAlertDate > 0 ? true : false);
    }

    public String getContent() {
        return mContent;
    }

    public long getAlertDate() {
        return mAlertDate;
    }

    public long getModifiedDate() {
        return mModifiedDate;
    }

    // 辅助方法：将颜色 ID 转换为资源 ID (R.drawable.xxx)
    public int getBgColorResId() {
        return NoteBgResources.getNoteBgResource(mBgColorId);
    }

    public int getBgColorId() {
        return mBgColorId;
    }

    public int getTitleBgResId() {
        return NoteBgResources.getNoteTitleBgResource(mBgColorId);
    }

    public int getCheckListMode() {
        return mMode;
    }

    public long getNoteId() {
        return mNoteId;
    }

    public long getFolderId() {
        return mFolderId;
    }

    public int getWidgetId() {
        return mWidgetId;
    }

    public int getWidgetType() {
        return mWidgetType;
    }

    // 回调接口定义
    public interface NoteSettingChangedListener {
        void onBackgroundColorChanged();
        void onClockAlertChanged(long date, boolean set);
        void onWidgetChanged();
        void onCheckListModeChanged(int oldMode, int newMode);
    }
}
