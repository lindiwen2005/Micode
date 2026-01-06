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
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.gtask.exception.ActionFailureException;
import net.micode.notes.tool.GTaskStringUtils;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;


/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date: 2025/12/23 17:15
 * @Description: 这个类代表Google Tasks里的一个“任务列表”，在咱们App里对应的就是“文件夹”。它管理着一堆Task对象。
 */
public class TaskList extends Node {
    // 日志TAG
    private static final String TAG = TaskList.class.getSimpleName();

    private int mIndex; // 任务列表的索引位置

    private ArrayList<Task> mChildren; // 用一个List来存放这个列表下的所有任务

    public TaskList() {
        super(); // 调用父类的构造函数
        mChildren = new ArrayList<Task>(); // new一个list出来，准备装东西
        mIndex = 1;
    }

    // 生成'创建'任务列表的JSON数据包，发给服务器用
    public JSONObject getCreateAction(int actionId) {
        JSONObject js = new JSONObject();

        try {
            // action_type: 告诉服务器，操作类型是“创建”
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_CREATE);

            // action_id: 本次操作的唯一ID
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, actionId);

            // index: 任务列表的位置
            js.put(GTaskStringUtils.GTASK_JSON_INDEX, mIndex);

            // entity_delta: 存放这个任务列表的核心信息
            JSONObject entity = new JSONObject();
            entity.put(GTaskStringUtils.GTASK_JSON_NAME, getName());
            entity.put(GTaskStringUtils.GTASK_JSON_CREATOR_ID, "null");
            // 注意，这里的类型是GROUP，和Task的TASK不一样
            entity.put(GTaskStringUtils.GTASK_JSON_ENTITY_TYPE,
                    GTaskStringUtils.GTASK_JSON_TYPE_GROUP);
            js.put(GTaskStringUtils.GTASK_JSON_ENTITY_DELTA, entity);

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("fail to generate tasklist-create jsonobject");
        }

        return js;
    }

    // 生成'更新'任务列表的JSON数据包
    public JSONObject getUpdateAction(int actionId) {
        JSONObject js = new JSONObject();

        try {
            // action_type: 这次是“更新”
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_UPDATE);

            // action_id: 本次操作的ID
            js.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, actionId);

            // id: 告诉服务器要更新的是哪一个
            js.put(GTaskStringUtils.GTASK_JSON_ID, getGid());

            // entity_delta: 存放变化了的数据，比如名字改了，或者被删了
            JSONObject entity = new JSONObject();
            entity.put(GTaskStringUtils.GTASK_JSON_NAME, getName());
            entity.put(GTaskStringUtils.GTASK_JSON_DELETED, getDeleted());
            js.put(GTaskStringUtils.GTASK_JSON_ENTITY_DELTA, entity);

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("fail to generate tasklist-update jsonobject");
        }

        return js;
    }
    // 用服务器返回的JSON数据，填充任务列表的属性
    public void setContentByRemoteJSON(JSONObject js) {
        if (js != null) {
            try {
                // id: 服务器分配的唯一ID
                if (js.has(GTaskStringUtils.GTASK_JSON_ID)) {
                    setGid(js.getString(GTaskStringUtils.GTASK_JSON_ID));
                }

                // last_modified: 最后修改时间，同步的关键
                if (js.has(GTaskStringUtils.GTASK_JSON_LAST_MODIFIED)) {
                    setLastModified(js.getLong(GTaskStringUtils.GTASK_JSON_LAST_MODIFIED));
                }

                // name: 任务列表的名字
                if (js.has(GTaskStringUtils.GTASK_JSON_NAME)) {
                    setName(js.getString(GTaskStringUtils.GTASK_JSON_NAME));
                }

            } catch (JSONException e) {
                Log.e(TAG, e.toString());
                e.printStackTrace();
                throw new ActionFailureException("fail to get tasklist content from jsonobject");
            }
        }
    }

    // 用本地数据库里的JSON数据，填充任务列表的属性
    public void setContentByLocalJSON(JSONObject js) {
        // 先做个防御性编程，检查传入的js是否有效
        if (js == null || !js.has(GTaskStringUtils.META_HEAD_NOTE)) {
            Log.w(TAG, "setContentByLocalJSON: nothing is avaiable");
        }

        try {
            JSONObject folder = js.getJSONObject(GTaskStringUtils.META_HEAD_NOTE);

            // 根据本地文件夹的类型来设置任务列表的名字，这里有个特殊的"MIUI_"前缀，应该是为了区分
            if (folder.getInt(NoteColumns.TYPE) == Notes.TYPE_FOLDER) {
                String name = folder.getString(NoteColumns.SNIPPET);
                setName(GTaskStringUtils.MIUI_FOLDER_PREFFIX + name);
            } else if (folder.getInt(NoteColumns.TYPE) == Notes.TYPE_SYSTEM) {
                // 系统文件夹要做特殊判断，根据ID来区分是哪个
                if (folder.getLong(NoteColumns.ID) == Notes.ID_ROOT_FOLDER)
                    setName(GTaskStringUtils.MIUI_FOLDER_PREFFIX + GTaskStringUtils.FOLDER_DEFAULT);
                else if (folder.getLong(NoteColumns.ID) == Notes.ID_CALL_RECORD_FOLDER)
                    setName(GTaskStringUtils.MIUI_FOLDER_PREFFIX
                            + GTaskStringUtils.FOLDER_CALL_NOTE);
                else
                    Log.e(TAG, "invalid system folder");
            } else {
                Log.e(TAG, "error type");
            }
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
        }
    }

    // 反过来，把任务列表对象转换成本地数据库要存的JSON格式
    public JSONObject getLocalJSONFromContent() {
        try {
            JSONObject js = new JSONObject();
            JSONObject folder = new JSONObject();

            String folderName = getName();
            // 如果名字里有约定的前缀，就把它去掉再存，保证本地数据是干净的
            if (getName().startsWith(GTaskStringUtils.MIUI_FOLDER_PREFFIX))
                folderName = folderName.substring(GTaskStringUtils.MIUI_FOLDER_PREFFIX.length(),
                        folderName.length());
            folder.put(NoteColumns.SNIPPET, folderName);
            // 根据名字判断是系统文件夹还是普通文件夹，然后设置正确的类型
            if (folderName.equals(GTaskStringUtils.FOLDER_DEFAULT)
                    || folderName.equals(GTaskStringUtils.FOLDER_CALL_NOTE))
                folder.put(NoteColumns.TYPE, Notes.TYPE_SYSTEM);
            else
                folder.put(NoteColumns.TYPE, Notes.TYPE_FOLDER);

            js.put(GTaskStringUtils.META_HEAD_NOTE, folder);

            return js;
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            return null;
        }
    }
    // 比较本地和远程数据，决定同步策略
    public int getSyncAction(Cursor c) {
        try {
            if (c.getInt(SqlNote.LOCAL_MODIFIED_COLUMN) == 0) {
                // Case 1: 本地数据从上次同步以来，没被修改过
                if (c.getLong(SqlNote.SYNC_ID_COLUMN) == getLastModified()) {
                    // 两边的时间戳一样，说明都没动，啥也不用干
                    return SYNC_ACTION_NONE;
                } else {
                    // 服务器数据更新了，用服务器的覆盖本地
                    return SYNC_ACTION_UPDATE_LOCAL;
                }
            } else {
                // Case 2: 本地数据被修改了
                // 先做个安全检查，看gid对不对得上
                if (!c.getString(SqlNote.GTASK_ID_COLUMN).equals(getGid())) {
                    Log.e(TAG, "gtask id doesn't match");
                    return SYNC_ACTION_ERROR;
                }
                if (c.getLong(SqlNote.SYNC_ID_COLUMN) == getLastModified()) {
                    // 只有本地改了，服务器没动，那就把本地的修改推到服务器
                    return SYNC_ACTION_UPDATE_REMOTE;
                } else {
                    // 发生冲突，两边都改了。这里的策略是直接用本地的覆盖服务器，简单粗暴但有效
                    return SYNC_ACTION_UPDATE_REMOTE;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
        }

        return SYNC_ACTION_ERROR;
    }

    public int getChildTaskCount() {
        return mChildren.size();
    }

    // 添加一个子任务到列表末尾
    public boolean addChildTask(Task task) {
        boolean ret = false;
        if (task != null && !mChildren.contains(task)) { // 避免空指针和重复添加
            ret = mChildren.add(task);
            if (ret) {
                // 加到列表里只是第一步，关键是要维护好任务之间的前后关系(priorSibling)和父子关系(parent)
                task.setPriorSibling(mChildren.isEmpty() ? null : mChildren
                        .get(mChildren.size() - 1));
                task.setParent(this);
            }
        }
        return ret;
    }

    // 在指定位置插入一个子任务
    public boolean addChildTask(Task task, int index) {
        if (index < 0 || index > mChildren.size()) {
            Log.e(TAG, "add child task: invalid index");
            return false;
        }

        int pos = mChildren.indexOf(task);
        if (task != null && pos == -1) { // 同样，任务不能为null，也不能已存在
            mChildren.add(index, task);

            // 插入后，需要更新新任务和它后面任务的前后关系，把链条接好
            Task preTask = null;
            Task afterTask = null;
            if (index != 0)
                preTask = mChildren.get(index - 1);
            if (index != mChildren.size() - 1)
                afterTask = mChildren.get(index + 1);

            task.setPriorSibling(preTask);
            if (afterTask != null)
                afterTask.setPriorSibling(task);
        }

        return true;
    }

    // 移除一个子任务
    public boolean removeChildTask(Task task) {
        boolean ret = false;
        int index = mChildren.indexOf(task);
        if (index != -1) { // 必须先找到这个任务
            ret = mChildren.remove(task);

            if (ret) {
                // 移除后，也要把它的父子关系和前后关系都断开，让它变成一个“孤儿”
                task.setPriorSibling(null);
                task.setParent(null);

                // 并且把断开的链条重新接上，让它后面的任务指向它前面的任务
                if (index != mChildren.size()) {
                    mChildren.get(index).setPriorSibling(
                            index == 0 ? null : mChildren.get(index - 1));
                }
            }
        }
        return ret;
    }

    // 移动一个子任务到新的位置
    public boolean moveChildTask(Task task, int index) {
        // 边界条件检查，防止数组越界
        if (index < 0 || index >= mChildren.size()) {
            Log.e(TAG, "move child task: invalid index");
            return false;
        }

        int pos = mChildren.indexOf(task);
        if (pos == -1) { // 要移动的任务必须得在列表里
            Log.e(TAG, "move child task: the task should in the list");
            return false;
        }

        // 如果位置没变，就不用折腾了
        if (pos == index)
            return true;
        // 这个实现很巧妙，移动操作 = 先移除 + 再插入，代码复用得很好
        return (removeChildTask(task) && addChildTask(task, index));
    }

    // 通过Gid找到一个子任务
    public Task findChildTaskByGid(String gid) {
        for (int i = 0; i < mChildren.size(); i++) {
            Task t = mChildren.get(i);
            if (t.getGid().equals(gid)) {
                return t;
            }
        }
        return null;
    }

    public int getChildTaskIndex(Task task) {
        return mChildren.indexOf(task);
    }

    public Task getChildTaskByIndex(int index) {
        if (index < 0 || index >= mChildren.size()) {
            Log.e(TAG, "getTaskByIndex: invalid index");
            return null;
        }
        return mChildren.get(index);
    }

    // 这个命名不太规范，Chil应该是Child，建议改成findChildTaskByGid，和上面那个方法统一
    public Task getChilTaskByGid(String gid) {
        for (Task task : mChildren) {
            if (task.getGid().equals(gid))
                return task;
        }
        return null;
    }

    public ArrayList<Task> getChildTaskList() {
        return this.mChildren;
    }

    public void setIndex(int index) {
        this.mIndex = index;
    }

    public int getIndex() {
        return this.mIndex;
    }
}