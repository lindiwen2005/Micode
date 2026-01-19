/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.DialogInterface.OnClickListener;
import android.content.DialogInterface.OnDismissListener;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Window;
import android.view.WindowManager;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.tool.DataUtils;

import java.io.IOException;

/**
 * 闹钟弹窗 Activity (UI Layer)
 * <p>
 * 职责：
 * 1. 当定时提醒触发时启动，负责弹出对话框提醒用户。
 * 2. 播放闹钟铃声。
 * 3. 处理屏幕唤醒逻辑 (即使手机处于锁屏或休眠状态也能显示)。
 * 4. 提供入口让用户点击进入便签查看详情。
 * <p>
 * 交互模式：这是一个 Dialog 样式的 Activity (在 Manifest 中配置)，
 * 实现 OnClickListener 和 OnDismissListener 来处理对话框交互。
 */
public class AlarmAlertActivity extends Activity implements OnClickListener, OnDismissListener {
    private long mNoteId;       // 关联的便签 ID
    private String mSnippet;    // 便签摘要内容
    private static final int SNIPPET_PREW_MAX_LEN = 60; // 摘要截取最大长度
    MediaPlayer mPlayer;        // 用于播放闹钟声音

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        // 设置窗口 Flag：允许在锁屏界面之上显示
        final Window win = getWindow();
        win.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);

        // 如果屏幕是关闭的，需要强制唤醒屏幕
        if (!isScreenOn()) {
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR);
        }

        Intent intent = getIntent();

        try {
            // 从 Intent 的 Data URI 中解析便签 ID
            // 格式通常为: content://.../note/123
            mNoteId = Long.valueOf(intent.getData().getPathSegments().get(1));

            // 获取并处理便签摘要，过长则截断
            mSnippet = DataUtils.getSnippetById(this.getContentResolver(), mNoteId);
            mSnippet = mSnippet.length() > SNIPPET_PREW_MAX_LEN ? mSnippet.substring(0,
                    SNIPPET_PREW_MAX_LEN) + getResources().getString(R.string.notelist_string_info)
                    : mSnippet;
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
            return;
        }

        mPlayer = new MediaPlayer();
        // 检查数据库中该便签是否还存在 (防止用户在闹钟响之前已经删除了便签)
        if (DataUtils.visibleInNoteDatabase(getContentResolver(), mNoteId, Notes.TYPE_NOTE)) {
            showActionDialog(); // 显示弹窗
            playAlarmSound();   // 播放声音
        } else {
            finish();
        }
    }

    /**
     * 检查屏幕是否处于点亮状态
     */
    private boolean isScreenOn() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm.isScreenOn();
    }

    /**
     * 播放闹钟音效
     * 使用系统默认的闹钟铃声，并根据系统静音设置调整音量流类型。
     */
    private void playAlarmSound() {
        // 获取系统默认闹钟铃声的 URI
        Uri url = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM);

        // 获取系统的静音模式设置
        int silentModeStreams = Settings.System.getInt(getContentResolver(),
                Settings.System.MODE_RINGER_STREAMS_AFFECTED, 0);

        // 如果闹钟流被包含在静音模式中，则跟随系统设置；否则强制使用闹钟音量流
        if ((silentModeStreams & (1 << AudioManager.STREAM_ALARM)) != 0) {
            mPlayer.setAudioStreamType(silentModeStreams);
        } else {
            mPlayer.setAudioStreamType(AudioManager.STREAM_ALARM);
        }
        try {
            mPlayer.setDataSource(this, url);
            mPlayer.prepare();
            mPlayer.setLooping(true); // 循环播放
            mPlayer.start();
        } catch (IllegalArgumentException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        } catch (SecurityException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        } catch (IllegalStateException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        } catch (IOException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
    }

    /**
     * 构建并显示提醒对话框
     */
    private void showActionDialog() {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this);
        dialog.setTitle(R.string.app_name);
        dialog.setMessage(mSnippet);
        // "确定" 按钮：仅关闭弹窗
        dialog.setPositiveButton(R.string.notealert_ok, this);

        // "进入" 按钮：跳转到便签编辑页
        // 逻辑细节：只有当屏幕原本就是亮着的时候，才显示这个按钮。
        // 如果屏幕是黑的（被闹钟唤醒），可能用户只想看一眼，不一定要解锁进去编辑。
        if (isScreenOn()) {
            dialog.setNegativeButton(R.string.notealert_enter, this);
        }
        dialog.show().setOnDismissListener(this);
    }

    /**
     * 处理对话框按钮点击事件
     */
    public void onClick(DialogInterface dialog, int which) {
        switch (which) {
            case DialogInterface.BUTTON_NEGATIVE: // 点击了 "进入"
                Intent intent = new Intent(this, NoteEditActivity.class);
                intent.setAction(Intent.ACTION_VIEW);
                intent.putExtra(Intent.EXTRA_UID, mNoteId);
                startActivity(intent);
                break;
            default:
                break;
        }
    }

    /**
     * 当对话框消失 (Dismiss) 时触发
     * 无论是点击按钮还是按返回键，都会触发此回调。
     */
    public void onDismiss(DialogInterface dialog) {
        stopAlarmSound();
        finish(); // 关闭 Activity
    }

    /**
     * 停止播放声音并释放资源
     */
    private void stopAlarmSound() {
        if (mPlayer != null) {
            mPlayer.stop();
            mPlayer.release();
            mPlayer = null;
        }
    }
}