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

package net.micode.notes.data;

import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.Data;
import android.telephony.PhoneNumberUtils;
import android.util.Log;

import java.util.HashMap;

/**
 * 联系人查询工具类
 * 负责根据电话号码从系统联系人数据库中获取对应的联系人姓名
 */
public class Contact {
    // 声明一个HashMap静态变量，用于缓存已查询过的电话号码和对应的联系人姓名，减少数据库查询次数
    private static HashMap<String, String> sContactCache;
    // 定义日志打印时的标签常量
    private static final String TAG = "Contact";

    /**
     * 定义数据库查询的筛选条件（SQL WHERE 子句）。
     * 逻辑如下：
     * 1. PHONE_NUMBERS_EQUAL: 比较数据库中的号码与传入的号码是否一致
     * 2. AND Data.MIMETYPE: 确保查询的数据类型是“电话号码”类型
     * 3. AND Data.RAW_CONTACT_ID: 通过子查询确保该联系人在 phone_lookup 表中存在（即有效联系人）
     */
    private static final String CALLER_ID_SELECTION = "PHONE_NUMBERS_EQUAL(" + Phone.NUMBER
    + ",?) AND " + Data.MIMETYPE + "='" + Phone.CONTENT_ITEM_TYPE + "'"
    + " AND " + Data.RAW_CONTACT_ID + " IN "
            + "(SELECT raw_contact_id "
            + " FROM phone_lookup"
            + " WHERE min_match = '+')";

    /**
     * 根据电话号码获取联系人姓名
     * @param context 上下文对象，用于获取ContentResolver
     * @param phoneNumber 需要查询的电话号码
     * @return 如果找到联系人则返回姓名，否则返回null
     */
    public static String getContact(Context context, String phoneNumber) {
        // 如果缓存对象尚未初始化，则创建一个新的HashMap实例
        if(sContactCache == null) {
            sContactCache = new HashMap<String, String>();
        }

        // 先检查缓存中是否已存在该号码，如果存在直接返回缓存中的姓名，避免重复查询数据库
        if(sContactCache.containsKey(phoneNumber)) {
            return sContactCache.get(phoneNumber);
        }

        // 将筛选条件字符串中的占位符 '+' 替换为该号码的最小匹配格式（去掉格式化符号等），用于SQL查询
        String selection = CALLER_ID_SELECTION.replace("+",
                PhoneNumberUtils.toCallerIDMinMatch(phoneNumber));

        // 使用 ContentResolver 查询 Data 表
        Cursor cursor = context.getContentResolver().query(
                Data.CONTENT_URI,
                new String [] { Phone.DISPLAY_NAME },
                selection,
                new String[] { phoneNumber },
                null);

        // 判断游标是否不为空，并尝试移动到第一条记录（如果返回值为true，说明查询到了数据）
        if (cursor != null && cursor.moveToFirst()) {
            try {
                // 获取结果集中第一列的数据（即 Phone.DISPLAY_NAME）
                String name = cursor.getString(0);
                // 将查询到的号码和姓名存入缓存，供下次直接使用
                sContactCache.put(phoneNumber, name);
                return name;
            } catch (IndexOutOfBoundsException e) {
                // 捕获可能发生的数组越界异常并打印错误日志
                Log.e(TAG, " Cursor get string error " + e.toString());
                return null;
            } finally {
                // 无论是否发生异常，都必须关闭游标以释放资源，防止内存泄漏
                cursor.close();
            }
        }
        else {
            // 打印调试日志并返回null
            Log.d(TAG, "No contact matched with number:" + phoneNumber);
            return null;
        }
    }
}
