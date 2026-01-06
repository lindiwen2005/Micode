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

import android.database.Cursor;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.gtask.exception.ActionFailureException;
import net.micode.notes.tool.GTaskStringUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;


/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date: 2025/12/20 16:45
 * @Description: 这个类代表Google Tasks里的一个具体任务。它负责把任务信息打包成JSON发给服务器，或者解析服务器返回的JSON。
 */
public class Task extends Node {
    private static final String TAG = Task.class.getSimpleName();

    private boolean mCompleted; // 任务是否完成
    private String mNotes; // 任务的备注信息
    private JSONObject mMetaInfo; // 从本地数据库读出来的元数据，JSON格式，同步时很有用
    private Task mPriorSibling; // 指向上一个任务，Google Tasks用这个来排序
    private TaskList mParent; // 这个任务属于哪个TaskList

    public Task() {
        super(); // 用父类的构造函数完成一些基础初始化
        mCompleted = false;
        mNotes = null;
        mPriorSibling = null;
        mParent = null;
        mMetaInfo = null;
    }

    /**
      当要创建一个新任务时，用这个方法来生成发给服务器的JSON数据包。
     */
    public JSONObject getCreateAction(int actionId) {
        JSONObject js = new JSONObject();

        try {
            // action_type: 告诉服务器，咱们这次是要“创建”
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_CREATE);

            // action_id: 本次操作的唯一ID
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, actionId);

            // index: 这个新任务在列表里的位置
            js.put(GTaskStringUtils.GTASK_JSON_INDEX, mParent.getChildTaskIndex(this));

            // entity_delta: 这里面放的是任务本身的核心数据
            JSONObject entity = new JSONObject();
            entity.put(GTaskStringUtils.GTASK_JSON_NAME, getName()); // 任务名
            entity.put(GTaskStringUtils.GTASK_JSON_CREATOR_ID, "null");
            entity.put(GTaskStringUtils.GTASK_JSON_ENTITY_TYPE,
                    GTaskStringUtils.GTASK_JSON_TYPE_TASK);
            if (getNotes() != null) {
                entity.put(GTaskStringUtils.GTASK_JSON_NOTES, getNotes()); // 任务备注
            }
            js.put(GTaskStringUtils.GTASK_JSON_ENTITY_DELTA, entity);

            // parent_id: 告诉服务器，这个任务要创建在哪个任务列表下面
            js.put(GTaskStringUtils.GTASK_JSON_PARENT_ID, mParent.getGid());

            js.put(GTaskStringUtils.GTASK_JSON_DEST_PARENT_TYPE,
                    GTaskStringUtils.GTASK_JSON_TYPE_GROUP);

            // list_id: 任务列表的ID
            js.put(GTaskStringUtils.GTASK_JSON_LIST_ID, mParent.getGid());

            // prior_sibling_id: 它的前一个任务是谁，服务器靠这个来排序
            if (mPriorSibling != null) {
                js.put(GTaskStringUtils.GTASK_JSON_PRIOR_SIBLING_ID, mPriorSibling.getGid());
            }

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("fail to generate task-create jsonobject");
        }

        return js;
    }

    /**
     和上面那个对应，这个是用来生成“更新”任务的JSON数据包。
     */
    public JSONObject getUpdateAction(int actionId) {
        JSONObject js = new JSONObject();

        try {
            // 这次是“更新”操作
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_UPDATE);

            //  本次操作的ID
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, actionId);

            // id: 必须告诉服务器要更新的是哪个任务
            js.put(GTaskStringUtils.GTASK_JSON_ID, getGid());

            // entity_delta: 存放变化了的数据
            JSONObject entity = new JSONObject();
            entity.put(GTaskStringUtils.GTASK_JSON_NAME, getName());
            if (getNotes() != null) {
                entity.put(GTaskStringUtils.GTASK_JSON_NOTES, getNotes());
            }
            entity.put(GTaskStringUtils.GTASK_JSON_DELETED, getDeleted());
            js.put(GTaskStringUtils.GTASK_JSON_ENTITY_DELTA, entity);

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("fail to generate task-update jsonobject");
        }

        return js;
    }
    /**
     用从Google服务器返回的JSON数据，来设置Task对象的属性。
     */
    public void setContentByRemoteJSON(JSONObject js) {
        if (js != null) {
            try {
                // id: 服务器分配的唯一ID
                if (js.has(GTaskStringUtils.GTASK_JSON_ID)) {
                    setGid(js.getString(GTaskStringUtils.GTASK_JSON_ID));
                }

                // last_modified: 最后修改时间，这个是同步的关键
                if (js.has(GTaskStringUtils.GTASK_JSON_LAST_MODIFIED)) {
                    setLastModified(js.getLong(GTaskStringUtils.GTASK_JSON_LAST_MODIFIED));
                }

                // 任务名
                if (js.has(GTaskStringUtils.GTASK_JSON_NAME)) {
                    setName(js.getString(GTaskStringUtils.GTASK_JSON_NAME));
                }

                // 任务备注
                if (js.has(GTaskStringUtils.GTASK_JSON_NOTES)) {
                    setNotes(js.getString(GTaskStringUtils.GTASK_JSON_NOTES));
                }

                // 是否被删除
                if (js.has(GTaskStringUtils.GTASK_JSON_DELETED)) {
                    setDeleted(js.getBoolean(GTaskStringUtils.GTASK_JSON_DELETED));
                }

                // 是否已完成
                if (js.has(GTaskStringUtils.GTASK_JSON_COMPLETED)) {
                    setCompleted(js.getBoolean(GTaskStringUtils.GTASK_JSON_COMPLETED));
                }
            } catch (JSONException e) {
                Log.e(TAG, e.toString());
                e.printStackTrace();
                throw new ActionFailureException("fail to get task content from jsonobject");
            }
        }
    }

    /**
     这个是把我们自己本地数据库存的JSON，解析了来设置Task的属性。
     */
    public void setContentByLocalJSON(JSONObject js) {
        if (js == null || !js.has(GTaskStringUtils.META_HEAD_NOTE)
                || !js.has(GTaskStringUtils.META_HEAD_DATA)) {
            Log.w(TAG, "setContentByLocalJSON: nothing is avaiable");
            return;
        }

        try {
            // 本地JSON的结构和服务器返回的不一样，有note头和data头
            JSONObject note = js.getJSONObject(GTaskStringUtils.META_HEAD_NOTE);
            JSONArray dataArray = js.getJSONArray(GTaskStringUtils.META_HEAD_DATA);

            if (note.getInt(NoteColumns.TYPE) != Notes.TYPE_NOTE) {
                Log.e(TAG, "invalid type");
                return;
            }

            // 遍历data数组，找到真正存笔记内容的那一项，把它的内容作为任务名
            for (int i = 0; i < dataArray.length(); i++) {
                JSONObject data = dataArray.getJSONObject(i);
                if (TextUtils.equals(data.getString(DataColumns.MIME_TYPE), DataConstants.NOTE)) {
                    setName(data.getString(DataColumns.CONTENT));
                    break; // 找到了就不用再找了
                }
            }

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
        }
    }
    /**
     * @Author: 林迪文
     * @Updator: 林迪文
     * @Date: 2025/12/23 16:45
     * @Description: 把Task对象里的数据，转换成要存到本地数据库的那种JSON格式。
     */
    public JSONObject getLocalJSONFromContent() {
        String name = getName();
        try {
            if (mMetaInfo == null) {
                // 如果mMetaInfo是空的，说明这是一个从服务器上新拉下来的任务，本地还没有它的记录
                if (name == null) {
                    Log.w(TAG, "the note seems to be an empty one");
                    return null;
                }

                // 手动创建一个符合本地格式的JSON对象
                JSONObject js = new JSONObject();
                JSONObject note = new JSONObject();
                JSONArray dataArray = new JSONArray();
                JSONObject data = new JSONObject();
                data.put(DataColumns.CONTENT, name); // 把任务名存到content字段
                dataArray.put(data);
                js.put(GTaskStringUtils.META_HEAD_DATA, dataArray);
                note.put(NoteColumns.TYPE, Notes.TYPE_NOTE);
                js.put(GTaskStringUtils.META_HEAD_NOTE, note);
                return js;
            } else {
                // 如果mMetaInfo不是空，说明这个任务之前就在本地存过，我们直接在旧数据上修改就行
                JSONObject note = mMetaInfo.getJSONObject(GTaskStringUtils.META_HEAD_NOTE);
                JSONArray dataArray = mMetaInfo.getJSONArray(GTaskStringUtils.META_HEAD_DATA);

                for (int i = 0; i < dataArray.length(); i++) {
                    JSONObject data = dataArray.getJSONObject(i);
                    // 找到存内容的地方，用最新的任务名把它覆盖掉
                    if (TextUtils.equals(data.getString(DataColumns.MIME_TYPE), DataConstants.NOTE)) {
                        data.put(DataColumns.CONTENT, getName());
                        break;
                    }
                }

                note.put(NoteColumns.TYPE, Notes.TYPE_NOTE);
                return mMetaInfo;
            }
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            return null;
        }
    }

    // 把从数据库查出来的原始JSON存到mMetaInfo里
    public void setMetaInfo(MetaData metaData) {
        if (metaData != null && metaData.getNotes() != null) {
            try {
                mMetaInfo = new JSONObject(metaData.getNotes());
            } catch (JSONException e) {
                Log.w(TAG, e.toString());
                mMetaInfo = null;
            }
        }
    }

    /**
     这是同步的核心！比较本地数据和远程数据，决定下一步该干啥。
     */
    public int getSyncAction(Cursor c) {
        try {
            JSONObject noteInfo = null;
            // mMetaInfo 是从本地数据库的笔记内容里解析出来的JSON
            if (mMetaInfo != null && mMetaInfo.has(GTaskStringUtils.META_HEAD_NOTE)) {
                noteInfo = mMetaInfo.getJSONObject(GTaskStringUtils.META_HEAD_NOTE);
            }
            // 第一道检查：看元数据还在不在
            if (noteInfo == null) {
                Log.w(TAG, "it seems that note meta has been deleted");
                // 如果元数据没了，说明本地记录可能不完整了，干脆把当前任务的信息更新到服务器上，防止数据丢失。
                return SYNC_ACTION_UPDATE_REMOTE;
            }

            // 第二道检查：看元数据里有没有ID
            if (!noteInfo.has(NoteColumns.ID)) {
                Log.w(TAG, "remote note id seems to be deleted");
                // 元数据里连ID都没有，这数据肯定坏了。那就用服务器上的版本把它覆盖掉，修复一下。
                return SYNC_ACTION_UPDATE_LOCAL;
            }

            // 第三道检查：核对ID是否一致
            // 确认一下元数据里的ID和数据库游标(Cursor)里的ID是不是同一个。
            if (c.getLong(SqlNote.ID_COLUMN) != noteInfo.getLong(NoteColumns.ID)) {
                Log.w(TAG, "note id doesn't match");
                // 如果对不上，说明数据乱了，本地记录不可信，也得用服务器的来覆盖。
                return SYNC_ACTION_UPDATE_LOCAL;
            }

            // --- 核心逻辑开始 ---
            // 如果上面的检查都通过了，说明本地数据是基本健康的，可以开始比较时间戳了
            if (c.getInt(SqlNote.LOCAL_MODIFIED_COLUMN) == 0) {
                // Case 1: 本地数据从上次同步以来，没被修改过
                if (c.getLong(SqlNote.SYNC_ID_COLUMN) == getLastModified()) {
                    // 两边的时间戳一样，说明都没变，啥也不用干
                    return SYNC_ACTION_NONE;
                } else {
                    // 服务器上的时间戳更新，说明服务器上有新版本，应该用服务器的数据覆盖本地
                    return SYNC_ACTION_UPDATE_LOCAL;
                }
            } else {
                // Case 2: 本地数据被修改了
                // 在这里再确认下gtask id，双重保险
                if (!c.getString(SqlNote.GTASK_ID_COLUMN).equals(getGid())) {
                    Log.e(TAG, "gtask id doesn't match");
                    return SYNC_ACTION_ERROR;
                }
                if (c.getLong(SqlNote.SYNC_ID_COLUMN) == getLastModified()) {
                    // 只有本地改了，服务器没动，那就把本地的修改推到服务器
                    return SYNC_ACTION_UPDATE_REMOTE;
                } else {
                    // 两边都改了！这就是冲突，需要特殊处理
                    return SYNC_ACTION_UPDATE_CONFLICT;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
        }

        // 如果中间出了任何岔子，就返回错误状态
        return SYNC_ACTION_ERROR;
    }
    // 判断这个任务有没有实际内容，免得存一堆空任务
    public boolean isWorthSaving() {
        return mMetaInfo != null || (getName() != null && getName().trim().length() > 0)
                || (getNotes() != null && getNotes().trim().length() > 0);
    }

    // 下面都是些简单的get和set方法
    public void setCompleted(boolean completed) {
        this.mCompleted = completed;
    }

    public void setNotes(String notes) {
        this.mNotes = notes;
    }

    public void setPriorSibling(Task priorSibling) {
        this.mPriorSibling = priorSibling;
    }

    public void setParent(TaskList parent) {
        this.mParent = parent;
    }

    public boolean getCompleted() {
        return this.mCompleted;
    }

    public String getNotes() {
        return this.mNotes;
    }

    public Task getPriorSibling() {
        return this.mPriorSibling;
    }

    public TaskList getParent() {
        return this.mParent;
    }
}