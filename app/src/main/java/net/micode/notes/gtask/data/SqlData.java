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

package net.micode.notes.gtask.data;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.NotesDatabaseHelper.TABLE;
import net.micode.notes.gtask.exception.ActionFailureException;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date 2025/12/19 16:45
 *
 * 封装了 data 表的一行数据
 *
 * 这个类的作用，就是把数据库里的一行 data 数据，或者一个 JSON 对象，
 * 包装成一个 SqlData 对象。方便在同步的时候，进行比较和提交。
 * 它还记录了数据的变更，最后统一 commit 到数据库。
 */
public class SqlData {
    private static final String TAG = SqlData.class.getSimpleName(); // TAG，打日志用

    private static final int INVALID_ID = -99999; // 无效ID，-99999 这个值选得有点随意啊？

    // PROJECTION_DATA，查询投影，就是指定我们从 data 表里只要这几列数据
    public static final String[] PROJECTION_DATA = new String[] {
            DataColumns.ID, DataColumns.MIME_TYPE, DataColumns.CONTENT, DataColumns.DATA1,
            DataColumns.DATA3
    };

    // 下面这几个是上面投影列对应的索引，方便从 Cursor 里取值
    public static final int DATA_ID_COLUMN = 0;
    public static final int DATA_MIME_TYPE_COLUMN = 1;
    public static final int DATA_CONTENT_COLUMN = 2;
    public static final int DATA_CONTENT_DATA_1_COLUMN = 3;
    public static final int DATA_CONTENT_DATA_3_COLUMN = 4;

    private ContentResolver mContentResolver; // 内容解析器，用来跟数据库打交道

    private boolean mIsCreate; // 是不是新建模式的标志

    // 这几个字段，就是 data 表里一行数据的内容
    private long mDataId;
    private String mDataMimeType;
    private String mDataContent;
    private long mDataContentData1;
    private String mDataContentData3;

    // ContentValues，就是个键值对集合，专门用来存放有变化的数据，等会儿一次性提交
    private ContentValues mDiffDataValues;

    // 构造函数1: 创建一个全新的、空的 SqlData 对象
    public SqlData(Context context) {
        mContentResolver = context.getContentResolver(); // 从 context 里拿到 ContentResolver
        mIsCreate = true; // 标记为“新建”
        mDataId = INVALID_ID;
        mDataMimeType = DataConstants.NOTE; // 默认是普通笔记类型
        mDataContent = "";
        mDataContentData1 = 0;
        mDataContentData3 = "";
        mDiffDataValues = new ContentValues();
    }

    // 构造函数2: 从数据库游标 Cursor 里加载数据，创建一个已存在的 SqlData 对象
    public SqlData(Context context, Cursor c) {
        mContentResolver = context.getContentResolver();
        mIsCreate = false; // 标记为“已存在”
        loadFromCursor(c); // 用游标里的数据，把这个对象的各个字段都填上
        mDiffDataValues = new ContentValues();
    }

    // 从游标 Cursor 里读取数据，初始化对象的各个字段
    private void loadFromCursor(Cursor c) {
        mDataId = c.getLong(DATA_ID_COLUMN);
        mDataMimeType = c.getString(DATA_MIME_TYPE_COLUMN);
        mDataContent = c.getString(DATA_CONTENT_COLUMN);
        mDataContentData1 = c.getLong(DATA_CONTENT_DATA_1_COLUMN);
        mDataContentData3 = c.getString(DATA_CONTENT_DATA_3_COLUMN);
    }

    /**
     * 用 JSON 对象来更新 SqlData 的内容。
     * 它会比较 JSON 里的值和当前对象里的值，把不一样的地方记在 mDiffDataValues 里。
     */
    public void setContent(JSONObject js) throws JSONException {
        // 先用 has 判断一下 JSON 里有没有这个字段，免得直接 get 报错
        long dataId = js.has(DataColumns.ID) ? js.getLong(DataColumns.ID) : INVALID_ID;
        // 如果是新建模式，或者ID变了，就把新ID加到差异集合里
        if (mIsCreate || mDataId != dataId) {
            mDiffDataValues.put(DataColumns.ID, dataId);
        }
        mDataId = dataId;

        String dataMimeType = js.has(DataColumns.MIME_TYPE) ? js.getString(DataColumns.MIME_TYPE)
                : DataConstants.NOTE;
        if (mIsCreate || !mDataMimeType.equals(dataMimeType)) {
            mDiffDataValues.put(DataColumns.MIME_TYPE, dataMimeType);
        }
        mDataMimeType = dataMimeType;

        String dataContent = js.has(DataColumns.CONTENT) ? js.getString(DataColumns.CONTENT) : "";
        if (mIsCreate || !mDataContent.equals(dataContent)) {
            mDiffDataValues.put(DataColumns.CONTENT, dataContent);
        }
        mDataContent = dataContent;

        long dataContentData1 = js.has(DataColumns.DATA1) ? js.getLong(DataColumns.DATA1) : 0;
        if (mIsCreate || mDataContentData1 != dataContentData1) {
            mDiffDataValues.put(DataColumns.DATA1, dataContentData1);
        }
        mDataContentData1 = dataContentData1;

        String dataContentData3 = js.has(DataColumns.DATA3) ? js.getString(DataColumns.DATA3) : "";
        if (mIsCreate || !mDataContentData3.equals(dataContentData3)) {
            mDiffDataValues.put(DataColumns.DATA3, dataContentData3);
        }
        mDataContentData3 = dataContentData3;
    }

    /**
     * 把当前 SqlData 对象的内容，打包成一个 JSON 对象返回。
     */
    public JSONObject getContent() throws JSONException {
        if (mIsCreate) {
            // 如果还是新建状态，说明还没往数据库里存，这时候转成JSON没啥意义
            Log.e(TAG, "it seems that we haven't created this in database yet");
            return null;
        }
        JSONObject js = new JSONObject();
        js.put(DataColumns.ID, mDataId);
        js.put(DataColumns.MIME_TYPE, mDataMimeType);
        js.put(DataColumns.CONTENT, mDataContent);
        js.put(DataColumns.DATA1, mDataContentData1);
        js.put(DataColumns.DATA3, mDataContentData3);
        return js;
    }

    /**
     * 把之前记录的所有变更（mDiffDataValues），一次性提交到数据库。
     */
    public void commit(long noteId, boolean validateVersion, long version) {

        if (mIsCreate) {
            // 新建模式，就执行 insert
            if (mDataId == INVALID_ID && mDiffDataValues.containsKey(DataColumns.ID)) {
                // 如果ID是无效的，就把它从要插入的数据里去掉，让数据库自己生成
                mDiffDataValues.remove(DataColumns.ID);
            }

            mDiffDataValues.put(DataColumns.NOTE_ID, noteId); // 别忘了把所属的 noteId 加上
            Uri uri = mContentResolver.insert(Notes.CONTENT_DATA_URI, mDiffDataValues);
            try {
                // 从返回的uri里，解析出新生成的ID
                mDataId = Long.valueOf(uri.getPathSegments().get(1));
            } catch (NumberFormatException e) {
                // 万一出错了，记个日志，然后抛个自定义的异常出去，告诉上层同步失败了
                Log.e(TAG, "Get note id error :" + e.toString());
                throw new ActionFailureException("create note failed");
            }
        } else {
            // 非新建模式，就执行 update
            if (mDiffDataValues.size() > 0) {
                int result = 0;
                if (!validateVersion) {
                    // 不需要版本验证，直接更新
                    result = mContentResolver.update(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mDataId), mDiffDataValues, null, null);
                } else {
                    // 需要版本验证，这是一种乐观锁，防止同步的时候本地数据被意外修改
                    result = mContentResolver.update(ContentUris.withAppendedId(
                                    Notes.CONTENT_DATA_URI, mDataId), mDiffDataValues,
                            " ? in (SELECT " + NoteColumns.ID + " FROM " + TABLE.NOTE
                                    + " WHERE " + NoteColumns.VERSION + "=?)", new String[] {
                                    String.valueOf(noteId), String.valueOf(version)
                            });
                }
                if (result == 0) {
                    // 没更新成功，可能是版本冲突了
                    Log.w(TAG, "there is no update. maybe user updates note when syncing");
                }
            }
        }
        // 提交完了，就把差异集合清空，再把状态改成“已存在”
        mDiffDataValues.clear();
        mIsCreate = false;
    }

    public long getId() {
        return mDataId;
    }
}