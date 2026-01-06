package net.micode.notes.data;

import android.net.Uri;

/**
 * 数据库契约类
 * 定义了便签应用中 ContentProvider 所需的常量，包括 URI、MIME 类型、数据表字段名等。
 * 整个应用通过此类定义的常量来访问数据库资源。
 */
public class Notes {

    // ContentProvider 的唯一标识 Authority
    public static final String AUTHORITY = "micode_notes";

    // LogCat 日志标签
    public static final String TAG = "Notes";

    /**
     * 节点类型定义：
     * 用于 {@link NoteColumns#TYPE} 字段，区分当前数据行是便签、文件夹还是系统保留区
     */
    public static final int TYPE_NOTE     = 0; // 普通便签
    public static final int TYPE_FOLDER   = 1; // 文件夹
    public static final int TYPE_SYSTEM   = 2; // 系统保留类型

    /**
     * 系统预置文件夹的 ID 常量。
     * 这里的数值对应数据库中特定的文件夹记录 ID。
     */
    // 根目录（默认文件夹）的 ID
    public static final int ID_ROOT_FOLDER = 0;
    // 临时文件夹 ID
    public static final int ID_TEMPARAY_FOLDER = -1;
    // 通话记录文件夹 ID
    public static final int ID_CALL_RECORD_FOLDER = -2;
    // 回收站文件夹 ID
    public static final int ID_TRASH_FOLER = -3;

    /**
     * Intent 传递参数用的 Key 常量。
     * 用于 Activity 或 Service 之间传递特定的业务数据。
     */
    public static final String INTENT_EXTRA_ALERT_DATE = "net.micode.notes.alert_date";
    public static final String INTENT_EXTRA_BACKGROUND_ID = "net.micode.notes.background_color_id";
    public static final String INTENT_EXTRA_WIDGET_ID = "net.micode.notes.widget_id";
    public static final String INTENT_EXTRA_WIDGET_TYPE = "net.micode.notes.widget_type";
    public static final String INTENT_EXTRA_FOLDER_ID = "net.micode.notes.folder_id";
    public static final String INTENT_EXTRA_CALL_DATE = "net.micode.notes.call_date";

    /**
     * 桌面小部件（Widget）的类型标识
     */
    public static final int TYPE_WIDGET_INVALIDE      = -1;
    public static final int TYPE_WIDGET_2X            = 0;
    public static final int TYPE_WIDGET_4X            = 1;

    /**
     * 数据类型常量类
     * 集中管理不同业务类型对应的 MIME 字符串
     */
    public static class DataConstants {
        public static final String NOTE = TextNote.CONTENT_ITEM_TYPE;
        public static final String CALL_NOTE = CallNote.CONTENT_ITEM_TYPE;
    }

    /**
     * 用于访问 Note 表（存储便签元数据，如标题、修改时间、父文件夹）的 URI
     * 对应 content://micode_notes/note
     */
    public static final Uri CONTENT_NOTE_URI = Uri.parse("content://" + AUTHORITY + "/note");

    /**
     * 用于访问 Data 表（存储便签具体内容，如文本、电话号码）的 URI
     * 对应 content://micode_notes/data
     */
    public static final Uri CONTENT_DATA_URI = Uri.parse("content://" + AUTHORITY + "/data");

    /**
     * Note 表的列名定义
     * 该接口定义了便签和文件夹共用的基础属性字段
     */
    public interface NoteColumns {
        // 行的唯一标识 ID
        public static final String ID = "_id";

        // 父级 ID，指向所属文件夹的 ID
        public static final String PARENT_ID = "parent_id";

        // 创建时间
        public static final String CREATED_DATE = "created_date";

        // 最后修改时间
        public static final String MODIFIED_DATE = "modified_date";

        // 提醒时间
        public static final String ALERTED_DATE = "alert_date";

        // 摘要文本（用于在列表中显示的简短内容）
        public static final String SNIPPET = "snippet";

        // 关联的 Widget ID
        public static final String WIDGET_ID = "widget_id";

        // 关联的 Widget 类型
        public static final String WIDGET_TYPE = "widget_type";

        // 背景颜色 ID
        public static final String BG_COLOR_ID = "bg_color_id";

        // 是否包含附件（0:无, 1:有）
        public static final String HAS_ATTACHMENT = "has_attachment";

        // 文件夹下的便签数量（仅对文件夹类型有效）
        public static final String NOTES_COUNT = "notes_count";

        // 类型标识（对应 Notes.TYPE_* 常量）
        public static final String TYPE = "type";

        // 同步 ID（用于云同步）
        public static final String SYNC_ID = "sync_id";

        // 本地修改标识（用于判断是否需要同步到云端）
        public static final String LOCAL_MODIFIED = "local_modified";

        // 移入临时文件夹前的原始父 ID（用于恢复位置）
        public static final String ORIGIN_PARENT_ID = "origin_parent_id";

        // GTask 任务 ID（用于与 Google Task 同步）
        public static final String GTASK_ID = "gtask_id";

        // 版本号
        public static final String VERSION = "version";
    }

    /**
     * Data 表的列名定义
     * 这是一个通用数据表，DATA1-DATA5 的具体含义由 MIME_TYPE 决定
     */
    public interface DataColumns {
        // 行的唯一标识 ID
        public static final String ID = "_id";

        // 数据项的 MIME 类型，决定了后续 DATA 字段的解析方式
        public static final String MIME_TYPE = "mime_type";

        // 外键，关联到 Note 表的 ID
        public static final String NOTE_ID = "note_id";

        public static final String CREATED_DATE = "created_date";

        public static final String MODIFIED_DATE = "modified_date";

        // 通用内容字段（通常存储长文本）
        public static final String CONTENT = "content";

        // 通用整型数据列 1
        public static final String DATA1 = "data1";

        // 通用整型数据列 2
        public static final String DATA2 = "data2";

        // 通用文本数据列 3
        public static final String DATA3 = "data3";

        // 通用文本数据列 4
        public static final String DATA4 = "data4";

        // 通用文本数据列 5
        public static final String DATA5 = "data5";
    }

    /**
     * 文本便签的具体实现定义
     * 实现了 DataColumns 接口，将通用字段映射为文本便签特有的业务含义
     */
    public static final class TextNote implements DataColumns {
        /**
         * 模式标识
         * 映射到 DATA1 字段。
         * 1: 清单模式（Checklist）
         * 0: 普通文本模式
         */
        public static final String MODE = DATA1;

        // 清单模式的常量值
        public static final int MODE_CHECK_LIST = 1;

        // 文本便签的目录（集合）MIME 类型
        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/text_note";

        // 文本便签的单项 MIME 类型
        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/text_note";

        // 访问文本便签的专用 URI
        public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/text_note");
    }

    /**
     * 通话记录便签的具体实现定义
     * 将通用字段映射为通话记录特有的业务含义
     */
    public static final class CallNote implements DataColumns {
        /**
         * 通话日期
         * 映射到 DATA1 字段
         */
        public static final String CALL_DATE = DATA1;

        /**
         * 电话号码
         * 映射到 DATA3 字段
         */
        public static final String PHONE_NUMBER = DATA3;

        // 通话便签的目录（集合）MIME 类型
        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/call_note";

        // 通话便签的单项 MIME 类型
        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/call_note";

        // 访问通话便签的专用 URI
        public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/call_note");
    }
}