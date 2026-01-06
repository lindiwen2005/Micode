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

package net.micode.notes.gtask.remote;

import android.app.Activity;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date 2025/12/21 19:15
 * @Description 这个是后台同步Google任务的服务。别的页面通过发Intent来让它开始或者停止同步。它还会把同步的状态和进度广播出去，这样界面就能知道现在同步到哪一步了。
 */
public class GTaskSyncService extends Service {
    // 用这个名字作为key，从Intent里拿具体操作类型
    public final static String ACTION_STRING_NAME = "sync_action_type";

    public final static int ACTION_START_SYNC = 0; // 0代表开始同步

    public final static int ACTION_CANCEL_SYNC = 1; // 1代表取消同步

    public final static int ACTION_INVALID = 2; // 无效操作

    // 定义一个广播的名字，方便Activity接收
    public final static String GTASK_SERVICE_BROADCAST_NAME = "net.micode.notes.gtask.remote.gtask_sync_service";

    // 广播里用这个key存bool值，表示在不在同步
    public final static String GTASK_SERVICE_BROADCAST_IS_SYNCING = "isSyncing";

    // 广播里用这个key存进度信息
    public final static String GTASK_SERVICE_BROADCAST_PROGRESS_MSG = "progressMsg";

    // 同步任务的实例。static保证了整个应用里只有一个同步任务在跑
    private static GTaskASyncTask mSyncTask = null;

    // 存当前的同步进度信息，也是static的，方便随时获取
    private static String mSyncProgress = "";

    /**
     * 接收到“开始同步”的指令后，执行这里的逻辑
     */
    private void startSync() {
        // 先判断一下是不是已经在同步了，防止重复启动
        if (mSyncTask == null) {
            // new一个异步任务出来，准备开始干活
            mSyncTask = new GTaskASyncTask(this, new GTaskASyncTask.OnCompleteListener() {
                /**
                 * 这里传了个回调，等任务干完之后会执行onComplete
                 */
                public void onComplete() {
                    mSyncTask = null; // 任务结束了，把这个实例置空，这样下次才能再启动
                    sendBroadcast(""); // 发广播通知界面任务结束
                    stopSelf(); // 停
                }
            });
            sendBroadcast(""); // 任务刚开始，也发个广播通知一下
            mSyncTask.execute(); // 启动这个异步任务
        }
    }

    /**
     * 接收到“取消同步”的指令后，执行这里的逻辑
     */
    private void cancelSync() {
        // 确认一下任务是不是真的在跑，在跑才能取消
        if (mSyncTask != null) {
            mSyncTask.cancelSync(); // 调用任务自己的取消方法
        }
    }

    @Override
    public void onCreate() {
        // 服务第一次创建的时候，确保mSyncTask是空的
        mSyncTask = null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // 从传过来的Intent里拿出数据包
        Bundle bundle = intent.getExtras();
        // 看看数据包不为空，并且确实有我们需要的操作指令
        if (bundle != null && bundle.containsKey(ACTION_STRING_NAME)) {
            // 根据指令的类型，决定是开始还是取消
            switch (bundle.getInt(ACTION_STRING_NAME, ACTION_INVALID)) {
                case ACTION_START_SYNC:
                    startSync(); // 开始同步
                    break;
                case ACTION_CANCEL_SYNC:
                    cancelSync(); // 取消同步
                    break;
                default:
                    break;
            }
            // 如果服务被系统杀了，系统会尝试重启服务
            return START_STICKY;
        }
        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    public void onLowMemory() {
        // 系统内存不够时调用
        if (mSyncTask != null) {
            // 内存紧张，赶紧把正在跑的同步任务停了，别占资源
            mSyncTask.cancelSync();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        // 这个服务不支持绑定，所以直接返回null
        return null;
    }

    /**
     * 把同步的状态广播出去
     * @param msg 要广播出去的进度消息
     */
    public void sendBroadcast(String msg) {
        mSyncProgress = msg; // 先把最新的进度信息存到静态变量里
        Intent intent = new Intent(GTASK_SERVICE_BROADCAST_NAME); // 创建一个广播Intent，用我们之前定义好的名字
        // 把“是否在同步”和“进度消息”这两个信息塞到Intent里
        intent.putExtra(GTASK_SERVICE_BROADCAST_IS_SYNCING, mSyncTask != null);
        intent.putExtra(GTASK_SERVICE_BROADCAST_PROGRESS_MSG, msg);
        sendBroadcast(intent); // 发射,这样关心这个广播的组件（比如Activity）就能收到了
    }

    /**
     * 这是个静态方法，给外面的Activity用的，这样调用起来比较方便
     * @param activity 调用这个方法的Activity
     */
    public static void startSync(Activity activity) {
        // 把Activity的上下文传给GTaskManager
        GTaskManager.getInstance().setActivityContext(activity);
        Intent intent = new Intent(activity, GTaskSyncService.class); // 创建一个指向自己的Intent
        intent.putExtra(GTaskSyncService.ACTION_STRING_NAME, GTaskSyncService.ACTION_START_SYNC); // 在Intent里放一个“开始同步”的指令
        activity.startService(intent); // 启动服务
    }

    /**
     * 同样是给外面用的静态方法，用来取消同步
     * @param context 上下文环境
     */
    public static void cancelSync(Context context) {
        Intent intent = new Intent(context, GTaskSyncService.class);
        // 流程和startSync差不多，就是指令变成了“取消同步”
        intent.putExtra(GTaskSyncService.ACTION_STRING_NAME, GTaskSyncService.ACTION_CANCEL_SYNC);
        context.startService(intent);
    }

    /**
     * 提供一个静态方法，让外面能随时知道是不是正在同步
     */
    public static boolean isSyncing() {
        // 判断那个任务实例是不是null就行了
        return mSyncTask != null;
    }

    /**
     * 获取当前进度的静态方法
     */
    public static String getProgressString() {
        return mSyncProgress;
    }
}