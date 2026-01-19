/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.tool;

/**
 * GTask 字符串常量工具类 (Tool Layer)
 * <p>
 * 职责：
 * 1. 定义与 Google Tasks API 交互时所需的 JSON 字段键名 (Keys)。
 * 2. 定义同步操作的指令类型 (Action Types)。
 * 3. 定义小米便签在 GTask 中创建的特殊文件夹名称及元数据标识。
 * <p>
 * 说明：该类主要配合 {@link net.micode.notes.gtask.data} 包下的实体类使用，
 * 用于解析服务器返回的 JSON 或构建发送给服务器的 JSON。
 */
public class GTaskStringUtils {

    // =================================================================
    // GTask API 动作指令相关 (Action Operations)
    // 用于在批量同步请求中标识具体的操作类型
    // =================================================================

    public final static String GTASK_JSON_ACTION_ID = "action_id";

    public final static String GTASK_JSON_ACTION_LIST = "action_list";

    public final static String GTASK_JSON_ACTION_TYPE = "action_type";

    // 创建任务/列表指令
    public final static String GTASK_JSON_ACTION_TYPE_CREATE = "create";

    // 获取所有数据指令
    public final static String GTASK_JSON_ACTION_TYPE_GETALL = "get_all";

    // 移动任务指令 (改变父子关系或顺序)
    public final static String GTASK_JSON_ACTION_TYPE_MOVE = "move";

    // 更新任务内容指令
    public final static String GTASK_JSON_ACTION_TYPE_UPDATE = "update";


    // =================================================================
    // GTask JSON 数据字段 Key 定义 (Data Fields)
    // 对应 Google Tasks API 返回的 JSON 对象属性名
    // =================================================================

    public final static String GTASK_JSON_CREATOR_ID = "creator_id";

    public final static String GTASK_JSON_CHILD_ENTITY = "child_entity";

    public final static String GTASK_JSON_CLIENT_VERSION = "client_version";

    public final static String GTASK_JSON_COMPLETED = "completed"; // 完成时间

    public final static String GTASK_JSON_CURRENT_LIST_ID = "current_list_id";

    public final static String GTASK_JSON_DEFAULT_LIST_ID = "default_list_id";

    public final static String GTASK_JSON_DELETED = "deleted"; // 是否已删除

    public final static String GTASK_JSON_DEST_LIST = "dest_list";

    public final static String GTASK_JSON_DEST_PARENT = "dest_parent";

    public final static String GTASK_JSON_DEST_PARENT_TYPE = "dest_parent_type";

    public final static String GTASK_JSON_ENTITY_DELTA = "entity_delta"; // 增量数据

    public final static String GTASK_JSON_ENTITY_TYPE = "entity_type"; // 实体类型

    public final static String GTASK_JSON_GET_DELETED = "get_deleted";

    public final static String GTASK_JSON_ID = "id"; // GTask 唯一 ID

    public final static String GTASK_JSON_INDEX = "index"; // 排序索引

    public final static String GTASK_JSON_LAST_MODIFIED = "last_modified"; // 最后修改时间

    public final static String GTASK_JSON_LATEST_SYNC_POINT = "latest_sync_point";

    public final static String GTASK_JSON_LIST_ID = "list_id";

    public final static String GTASK_JSON_LISTS = "lists";

    public final static String GTASK_JSON_NAME = "name"; // 任务标题/列表名称

    public final static String GTASK_JSON_NEW_ID = "new_id";

    public final static String GTASK_JSON_NOTES = "notes"; // 任务备注/描述 (这里存储便签正文)

    public final static String GTASK_JSON_PARENT_ID = "parent_id";

    public final static String GTASK_JSON_PRIOR_SIBLING_ID = "prior_sibling_id"; // 前一个兄弟节点 ID

    public final static String GTASK_JSON_RESULTS = "results";

    public final static String GTASK_JSON_SOURCE_LIST = "source_list";

    public final static String GTASK_JSON_TASKS = "tasks";

    public final static String GTASK_JSON_TYPE = "type";

    public final static String GTASK_JSON_TYPE_GROUP = "GROUP"; // 列表类型

    public final static String GTASK_JSON_TYPE_TASK = "TASK";   // 任务类型

    public final static String GTASK_JSON_USER = "user";


    // =================================================================
    // 小米便签特定标识 (MIUI Specific)
    // 用于在 Google Tasks 中隔离和识别属于小米便签的数据
    // =================================================================

    // 文件夹名称前缀，用于识别小米便签创建的列表
    public final static String MIUI_FOLDER_PREFFIX = "[MIUI_Notes]";

    public final static String FOLDER_DEFAULT = "Default";

    public final static String FOLDER_CALL_NOTE = "Call_Note"; // 通话记录专用文件夹


    // =================================================================
    // 同步元数据标识 (Metadata)
    // 用于在 GTask 的备注字段中存储 JSON 格式的元信息
    // =================================================================

    public final static String FOLDER_META = "METADATA";

    public final static String META_HEAD_GTASK_ID = "meta_gid";

    public final static String META_HEAD_NOTE = "meta_note";

    public final static String META_HEAD_DATA = "meta_data";

    // 特殊的元数据任务名称，警告用户不要删除
    public final static String META_NOTE_NAME = "[META INFO] DON'T UPDATE AND DELETE";

}