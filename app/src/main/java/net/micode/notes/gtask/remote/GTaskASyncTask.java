/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may
 * obtain a copy of the License at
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

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;

import net.micode.notes.R;
import net.micode.notes.ui.NotesListActivity;
import net.micode.notes.ui.NotesPreferenceActivity;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date: 2025/12/21 16:10
 * @Description: 这是一个专门用来和 Google Tasks 进行同步的后台任务类。
 * 继承了 AsyncTask，专门用来处理耗时操作。
 * 把网络请求放到一个单独的线程里去做，这样就不会卡住主界面（UI线程）。
 */
public class GTaskASyncTask extends AsyncTask<Void, String, Integer> {

    // 给同步时弹出的通知栏消息一个唯一的ID，这样后面可以根据这个ID来更新或者取消它
    private static int GTASK_SYNC_NOTIFICATION_ID = 5234235;

    // 定义一个回调接口，当整个同步任务完成时，会通过这个接口通知调用者
    public interface OnCompleteListener {
        void onComplete();
    }

    private Context mContext; // 保存一个上下文引用，用来访问系统资源
    private NotificationManager mNotifiManager; // 用来发通知栏消息
    private GTaskManager mTaskManager; // 负责执行同步逻辑的管理类
    private OnCompleteListener mOnCompleteListener; // 任务完成后的回调监听器

    public GTaskASyncTask(Context context, OnCompleteListener listener) {
        mContext = context;
        mOnCompleteListener = listener;
        // 从系统服务里拿到 NotificationManager 的实例
        mNotifiManager = (NotificationManager) mContext
                .getSystemService(Context.NOTIFICATION_SERVICE);
        // 保证整个App里只有一个实例在工作
        mTaskManager = GTaskManager.getInstance();
    }

    // 提供一个公开的方法，让外部可以取消正在进行的同步任务
    public void cancelSync() {
        mTaskManager.cancelSync();
    }

    // 这是一个自定义的工具方法，方便在后台任务里调用，用来发布进度
    public void publishProgess(String message) {
        // 调用 AsyncTask 自带的 publishProgress 方法，它会触发 onProgressUpdate
        publishProgress(new String[] {
                message
        });
    }

    /**
     * @Description: 封装了创建和显示通知栏消息的逻辑。
     * @param tickerId 状态栏上滚动的提示文字的资源ID
     * @param content 通知栏里显示的详细内容
     */
    private void showNotification(int tickerId, String content) {
        PendingIntent pendingIntent;
        // 这里有个逻辑判断：如果同步成功，点击通知就跳到笔记列表；如果失败了，就跳到设置页面，方便用户检查账户设置
        if (tickerId != R.string.ticker_success) {
            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
                    NotesPreferenceActivity.class), PendingIntent.FLAG_IMMUTABLE);
        } else {
            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
                    NotesListActivity.class), PendingIntent.FLAG_IMMUTABLE);
        }

        // 使用 Builder 模式来创建 Notification 对象
        Notification.Builder builder = new Notification.Builder(mContext)
                .setSmallIcon(R.drawable.notification) // 设置小图标
                .setTicker(mContext.getString(tickerId)) // 设置滚动提示
                .setContentTitle(mContext.getString(R.string.app_name)) // 设置标题
                .setContentText(content) // 设置内容
                .setContentIntent(pendingIntent) // 设置点击事件
                .setDefaults(Notification.DEFAULT_LIGHTS)
                .setAutoCancel(true); // 点击后自动消失

        // 调用 notify 方法把通知发出去
        mNotifiManager.notify(GTASK_SYNC_NOTIFICATION_ID, builder.build());
    }

    @Override
    protected Integer doInBackground(Void... unused) {
        // 这是 AsyncTask 的核心，这个方法里的代码会在后台线程执行
        // 先发布一个进度，告诉用户正在登录
        publishProgess(mContext.getString(R.string.sync_progress_login, NotesPreferenceActivity
                .getSyncAccountName(mContext)));
        // 调用 GTaskManager 的 sync 方法来执行真正的同步操作，并把结果返回
        return mTaskManager.sync(mContext, this);
    }

    @Override
    protected void onProgressUpdate(String... progress) {
        // 这个方法在UI线程执行，用来响应后台的 publishProgress 调用
        // 1. 用传过来的进度信息更新通知栏
        showNotification(R.string.ticker_syncing, progress[0]);
        // 2. 如果任务是从 GTaskSyncService 启动的，就发个广播出去，让其他地方也能收到进度更新
        if (mContext instanceof GTaskSyncService) {
            ((GTaskSyncService) mContext).sendBroadcast(progress[0]);
        }
    }

    @Override
    protected void onPostExecute(Integer result) {
        // 当 doInBackground 执行完毕后，这个方法会在UI线程被调用
        // 根据返回的结果码，显示不同的通知，告诉用户同步是成功了还是失败了
        if (result == GTaskManager.STATE_SUCCESS) {
            showNotification(R.string.ticker_success, mContext.getString(
                    R.string.success_sync_account, mTaskManager.getSyncAccount()));
            // 同步成功后，记录一下当前的同步时间
            NotesPreferenceActivity.setLastSyncTime(mContext, System.currentTimeMillis());
        } else if (result == GTaskManager.STATE_NETWORK_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_network));
        } else if (result == GTaskManager.STATE_INTERNAL_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_internal));
        } else if (result == GTaskManager.STATE_SYNC_CANCELLED) {
            showNotification(R.string.ticker_cancel, mContext
                    .getString(R.string.error_sync_cancelled));
        }

        // 不管同步结果如何，只要任务结束了，就调用onComplete 方法
        if (mOnCompleteListener != null) {
            // 开了一个新线程去执行 onComplete
            new Thread(new Runnable() {
                public void run() {
                    mOnCompleteListener.onComplete();
                }
            }).start();
        }
    }
}