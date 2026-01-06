/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may not- use this file except in compliance with the License.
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

import org.json.JSONObject;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date 2025/12/23 16:20
 *
 * 同步节点类的基类
 *
 * 我觉得这个 Node 类就是个抽象模板，管你是便签还是文件夹，
 * 只要想跟 Google Tasks 同步，都得继承它。
 * 它把同步对象共有的属性和行为都抽出来了。
 */
public abstract class Node {
    /*
     * 定义了本地和云端数据对比后的几种同步状态。
     * 后面 getSyncAction 方法就是根据两边数据的差异，返回这些状态码。
     *
     * 0: 无需操作 (数据一致)
     * 1: 云端新增 (本地有，云端没有)
     * 2: 本地新增 (云端有，本地没有)
     * 3: 云端删除 (本地已删，云端还有)
     * 4: 本地删除 (云端已删，本地还有)
     * 5: 更新云端 (本地版本新)
     * 6: 更新本地 (云端版本新)
     * 7: 冲突 (两边都改了)
     * 8: 出错
     */
    public static final int SYNC_ACTION_NONE = 0;
    public static final int SYNC_ACTION_ADD_REMOTE = 1;
    public static final int SYNC_ACTION_ADD_LOCAL = 2;
    public static final int SYNC_ACTION_DEL_REMOTE = 3;
    public static final int SYNC_ACTION_DEL_LOCAL = 4;
    public static final int SYNC_ACTION_UPDATE_REMOTE = 5;
    public static final int SYNC_ACTION_UPDATE_LOCAL = 6;
    public static final int SYNC_ACTION_UPDATE_CONFLICT = 7;
    public static final int SYNC_ACTION_ERROR = 8;

    private String mGid; // Google那边给的唯一ID

    private String mName; // 笔记标题或者文件夹名

    private long mLastModified; // 最后修改时间，同步的时候就靠它比对新旧了

    private boolean mDeleted; // 删除标记，本地删了就标一下

    public Node() {
        // 构造函数，创建一个空的Node，把所有属性都初始化一下
        mGid = null;
        mName = "";
        mLastModified = 0;
        mDeleted = false;
    }

    // 下面这几个是抽象方法，也就是说，这个类只是个架子
    // 具体的便签(Task)和文件夹(TaskList)要自己去实现这些方法
    // 告诉程序到底怎么处理JSON数据，怎么判断同步状态

    /**
     * 把本地数据打包成JSON，用来在云端创建新条目
     * @param actionId 操作ID
     * @return 打包好的JSON对象
     */
    public abstract JSONObject getCreateAction(int actionId);

    /**
     * 把本地数据打包成JSON，用来更新云端已有条目
     * @param actionId 操作ID
     * @return 打包好的JSON对象
     */
    public abstract JSONObject getUpdateAction(int actionId);

    /**
     * 从Google服务器拉下来的JSON，解析完更新到这个Node对象里
     * @param js 从云端接收的JSON对象
     */
    public abstract void setContentByRemoteJSON(JSONObject js);

    /**
     * 从本地数据库（通过JSON格式）恢复数据到这个Node对象里
     * @param js 从本地数据库读取的JSON对象
     */
    public abstract void setContentByLocalJSON(JSONObject js);

    /**
     * 把Node对象里的内容，转换成JSON格式，方便存到本地数据库
     * @return 代表当前内容的JSON对象
     */
    public abstract JSONObject getLocalJSONFromContent();

    /**
     * 核心方法，比较当前Node对象和数据库里的Cursor
     * 看看谁新谁旧，然后返回一个上面定义好的同步状态码
     * @param c 数据库查询结果的游标
     * @return 同步状态码 (SYNC_ACTION_*)
     */
    public abstract int getSyncAction(Cursor c);

    // 下面这一堆就是常规的 getter 和 setter，用来读写私有变量
    public void setGid(String gid) {
        this.mGid = gid;
    }

    public void setName(String name) {
        this.mName = name;
    }

    public void setLastModified(long lastModified) {
        this.mLastModified = lastModified;
    }

    public void setDeleted(boolean deleted) {
        this.mDeleted = deleted;
    }

    public String getGid() {
        return this.mGid;
    }

    public String getName() {
        return this.mName;
    }

    public long getLastModified() {
        return this.mLastModified;
    }

    public boolean getDeleted() {
        return this.mDeleted;
    }
}