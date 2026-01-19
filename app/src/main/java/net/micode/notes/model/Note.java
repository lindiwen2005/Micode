package net.micode.notes.model;

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.OperationApplicationException;
import android.net.Uri;
import android.os.RemoteException;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;

import java.util.ArrayList;

/**
 * 便签实体类 (Model Layer)
 * <p>
 * 设计模式：数据缓冲 (Data Buffering)
 * 职责：
 * 1. 作为内存数据与 SQLite 数据库之间的中间层。
 * 2. 维护“脏数据”状态 (Dirty State)：仅缓存相对于数据库有变更的字段。
 * 3. 提供原子性的同步机制 (`syncNote`) 将变更写入 ContentProvider。
 * <p>
 * 结构说明：
 * 小米便签底层数据库采用了“主表(Note)-附表(Data)”分离的设计。
 * 本类对应主表，内部类 {@link NoteData} 对应附表。
 */
public class Note {
    /**
     * 存储主表（Note表）的差异数据。
     * key: 数据库列名, value: 修改后的值。
     * 只有被修改过的字段才会存在于此，未修改字段不占用内存。
     */
    private ContentValues mNoteDiffValues;

    /**
     * 内部类代理，负责管理该便签关联的具体内容数据（如文本正文、通话记录信息）。
     */
    private NoteData mNoteData;

    private static final String TAG = "Note";

    /**
     * 静态工厂方法：在数据库中初始化一条全新的便签记录。
     * <p>
     * 这是一个同步方法 (synchronized)，确保在高并发场景下（如批量导入或快速创建）
     * 不会因资源竞争导致 ID 生成错误或数据库锁死。
     *
     * @param context  Android 上下文，用于获取 ContentResolver。
     * @param folderId 新便签归属的文件夹 ID。
     * @return 新创建的便签在数据库中的唯一行 ID (ROWID)。
     * @throws IllegalStateException 如果数据库插入失败或无法获取新 ID。
     */
    public static synchronized long getNewNoteId(Context context, long folderId) {
        ContentValues values = new ContentValues();
        long createdTime = System.currentTimeMillis();

        // 初始化元数据：创建时间、修改时间、便签类型
        values.put(NoteColumns.CREATED_DATE, createdTime);
        values.put(NoteColumns.MODIFIED_DATE, createdTime);
        values.put(NoteColumns.TYPE, Notes.TYPE_NOTE);
        values.put(NoteColumns.LOCAL_MODIFIED, 1); // 标记为 1，表示该数据需同步至云端
        values.put(NoteColumns.PARENT_ID, folderId);

        // 执行数据库插入操作
        Uri uri = context.getContentResolver().insert(Notes.CONTENT_NOTE_URI, values);

        long noteId = 0;
        try {
            // ContentProvider 插入成功后返回的 URI 格式通常为: content://.../note/123
            // 此处解析 URI 获取末尾的 ID 部分
            noteId = Long.valueOf(uri.getPathSegments().get(1));
        } catch (NumberFormatException e) {
            Log.e(TAG, "Get note id error :" + e.toString());
            noteId = 0;
        }

        if (noteId == -1) {
            throw new IllegalStateException("Wrong note id:" + noteId);
        }
        return noteId;
    }

    public Note() {
        mNoteDiffValues = new ContentValues();
        mNoteData = new NoteData();
    }

    /**
     * 设置便签的主表属性（元数据）。
     * <p>
     * 逻辑说明：
     * 除了更新目标字段外，还会强制更新 {@link NoteColumns#LOCAL_MODIFIED} 和 {@link NoteColumns#MODIFIED_DATE}。
     * 这确保了任何属性的修改都会被标记为“脏数据”，从而在下次同步时被识别。
     *
     * @param key   数据库列名 (e.g., NoteColumns.BG_COLOR_ID)
     * @param value 要设置的值
     */
    public void setNoteValue(String key, String value) {
        mNoteDiffValues.put(key, value);
        mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
        mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
    }

    // 委托方法：将文本数据的设置操作转发给内部类处理
    public void setTextData(String key, String value) {
        mNoteData.setTextData(key, value);
    }

    // 委托方法：设置关联的文本数据行 ID
    public void setTextDataId(long id) {
        mNoteData.setTextDataId(id);
    }

    public long getTextDataId() {
        return mNoteData.mTextDataId;
    }

    // 委托方法：设置关联的通话记录数据行 ID
    public void setCallDataId(long id) {
        mNoteData.setCallDataId(id);
    }

    // 委托方法：将通话记录数据的设置操作转发给内部类处理
    public void setCallData(String key, String value) {
        mNoteData.setCallData(key, value);
    }

    /**
     * 检查当前内存对象是否包含未保存的修改。
     * <p>
     * 性能优化点：
     * 在执行昂贵的 I/O 操作前调用此方法，如果返回 false，可直接跳过数据库写入。
     *
     * @return true 表示有未提交的变更（主表或附表任一有变更）。
     */
    public boolean isLocalModified() {
        return mNoteDiffValues.size() > 0 || mNoteData.isLocalModified();
    }

    /**
     * 将内存中的变更同步写入数据库 (Flush changes to DB)。
     * <p>
     * 逻辑流程：
     * 1. 检查是否有变更，无变更则直接返回。
     * 2. 更新主表 (Note Table)。
     * 3. 更新附表 (Data Table)。
     *
     * @param context 上下文
     * @param noteId  目标便签 ID
     * @return true 表示同步成功（或无需同步），false 表示同步过程中出现严重错误。
     */
    public boolean syncNote(Context context, long noteId) {
        if (noteId <= 0) {
            throw new IllegalArgumentException("Wrong note id:" + noteId);
        }

        // 性能优化：无变更时不执行 I/O
        if (!isLocalModified()) {
            return true;
        }

        /*
         * 步骤 1: 更新主表 (Note Table)
         * 即使主表更新失败（极少情况），为了数据安全性，依然尝试继续更新附表数据。
         * 这种容错机制防止了因为元数据错误导致用户正文丢失。
         */
        if (context.getContentResolver().update(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId), mNoteDiffValues, null,
                null) == 0) {
            Log.e(TAG, "Update note error, should not happen");
        }
        // 清空主表差异缓存，防止重复提交
        mNoteDiffValues.clear();

        /*
         * 步骤 2: 更新附表 (Data Table)
         * 如果附表有脏数据，调用 pushIntoContentResolver 执行具体的 SQL 操作。
         */
        if (mNoteData.isLocalModified()
                && (mNoteData.pushIntoContentResolver(context, noteId) == null)) {
            return false;
        }

        return true;
    }

    /**
     * 内部类：负责管理便签的“内容数据” (Data Table)。
     * <p>
     * 架构背景：
     * 数据库设计采用 One-To-Many 关系（虽然业务上通常是一对一）。
     * 一个 Note ID 可以关联多行 Data 数据（一行存文本，一行存电话记录等）。
     * 此类封装了这种复杂的关联逻辑。
     */
    private class NoteData {
        private long mTextDataId; // 文本内容在 data 表中的行 ID
        private ContentValues mTextDataValues; // 文本内容的脏数据缓存

        private long mCallDataId; // 通话记录在 data 表中的行 ID
        private ContentValues mCallDataValues; // 通话记录的脏数据缓存

        private static final String TAG = "NoteData";

        public NoteData() {
            mTextDataValues = new ContentValues();
            mCallDataValues = new ContentValues();
            mTextDataId = 0;
            mCallDataId = 0;
        }

        // 检查是否有任何内容数据被修改
        boolean isLocalModified() {
            return mTextDataValues.size() > 0 || mCallDataValues.size() > 0;
        }

        void setTextDataId(long id) {
            if(id <= 0) {
                throw new IllegalArgumentException("Text data id should larger than 0");
            }
            mTextDataId = id;
        }

        void setCallDataId(long id) {
            if (id <= 0) {
                throw new IllegalArgumentException("Call data id should larger than 0");
            }
            mCallDataId = id;
        }

        // 设置通话记录数据，同时会副作用触发主表的“已修改”标记
        void setCallData(String key, String value) {
            mCallDataValues.put(key, value);
            mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
            mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        }

        // 设置文本数据，同时会副作用触发主表的“已修改”标记
        void setTextData(String key, String value) {
            mTextDataValues.put(key, value);
            mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
            mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        }

        /**
         * 将附表变更推送到数据库。
         * <p>
         * 核心逻辑：
         * 使用 {@link ContentProviderOperation} 构建批量操作。
         * 根据 ID 是否为 0 智能判断是执行 INSERT 还是 UPDATE。
         *
         * @param context 上下文
         * @param noteId  关联的主表 ID
         * @return 成功返回操作后的 URI，失败返回 null。
         */
        Uri pushIntoContentResolver(Context context, long noteId) {
            if (noteId <= 0) {
                throw new IllegalArgumentException("Wrong note id:" + noteId);
            }

            // 操作队列，用于 applyBatch 事务提交
            ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
            ContentProviderOperation.Builder builder = null;

            // --- 处理文本数据逻辑 ---
            if(mTextDataValues.size() > 0) {
                mTextDataValues.put(DataColumns.NOTE_ID, noteId);

                if (mTextDataId == 0) {
                    // Case A: 新数据 -> 执行 INSERT
                    mTextDataValues.put(DataColumns.MIME_TYPE, TextNote.CONTENT_ITEM_TYPE);
                    Uri uri = context.getContentResolver().insert(Notes.CONTENT_DATA_URI,
                            mTextDataValues);
                    try {
                        // 插入成功后，立即回填 ID，防止下次重复插入
                        setTextDataId(Long.valueOf(uri.getPathSegments().get(1)));
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Insert new text data fail with noteId" + noteId);
                        mTextDataValues.clear();
                        return null;
                    }
                } else {
                    // Case B: 已有数据 -> 执行 UPDATE
                    builder = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mTextDataId));
                    builder.withValues(mTextDataValues);
                    operationList.add(builder.build());
                }
                mTextDataValues.clear();
            }

            // --- 处理通话记录数据逻辑 (同上) ---
            if(mCallDataValues.size() > 0) {
                mCallDataValues.put(DataColumns.NOTE_ID, noteId);
                if (mCallDataId == 0) {
                    mCallDataValues.put(DataColumns.MIME_TYPE, CallNote.CONTENT_ITEM_TYPE);
                    Uri uri = context.getContentResolver().insert(Notes.CONTENT_DATA_URI,
                            mCallDataValues);
                    try {
                        setCallDataId(Long.valueOf(uri.getPathSegments().get(1)));
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Insert new call data fail with noteId" + noteId);
                        mCallDataValues.clear();
                        return null;
                    }
                } else {
                    builder = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mCallDataId));
                    builder.withValues(mCallDataValues);
                    operationList.add(builder.build());
                }
                mCallDataValues.clear();
            }

            // 执行批量事务提交
            if (operationList.size() > 0) {
                try {
                    ContentProviderResult[] results = context.getContentResolver().applyBatch(
                            Notes.AUTHORITY, operationList);
                    // 只要操作成功执行，返回主表 URI
                    return (results == null || results.length == 0 || results[0] == null) ? null
                            : ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId);
                } catch (RemoteException e) {
                    Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
                    return null;
                } catch (OperationApplicationException e) {
                    Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
                    return null;
                }
            }
            return null;
        }
    }
}