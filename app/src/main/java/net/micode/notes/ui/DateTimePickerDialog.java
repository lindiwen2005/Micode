/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import java.util.Calendar;

import net.micode.notes.R;
import net.micode.notes.ui.DateTimePicker;
import net.micode.notes.ui.DateTimePicker.OnDateTimeChangedListener;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.DialogInterface.OnClickListener;
import android.text.format.DateFormat;
import android.text.format.DateUtils;

/**
 * 日期时间选择对话框 (UI Component Wrapper)
 * <p>
 * 职责：
 * 1. 封装 {@link DateTimePicker} 自定义控件，使其以弹窗形式展示。
 * 2. 管理对话框的生命周期和按钮事件 (确定/取消)。
 * 3. 实时联动：当用户滚动内部的滚轮时，动态更新对话框的标题显示当前选择的时间。
 */
public class DateTimePickerDialog extends AlertDialog implements OnClickListener {

    private Calendar mDate = Calendar.getInstance(); // 当前选中的时间状态
    private boolean mIs24HourView;
    private OnDateTimeSetListener mOnDateTimeSetListener;
    private DateTimePicker mDateTimePicker; // 内部嵌入的自定义 View

    /**
     * 回调接口：当用户点击“确定”按钮时触发
     */
    public interface OnDateTimeSetListener {
        void OnDateTimeSet(AlertDialog dialog, long date);
    }

    public DateTimePickerDialog(Context context, long date) {
        super(context);
        // 1. 初始化内部自定义控件
        mDateTimePicker = new DateTimePicker(context);

        // 2. 将控件填充到 Dialog 的内容区域
        setView(mDateTimePicker);

        // 3. 设置联动监听：
        // 当内部 DateTimePicker 的滚轮发生变化时，同步更新 mDate，并刷新 Dialog 的标题
        mDateTimePicker.setOnDateTimeChangedListener(new OnDateTimeChangedListener() {
            public void onDateTimeChanged(DateTimePicker view, int year, int month,
                                          int dayOfMonth, int hourOfDay, int minute) {
                mDate.set(Calendar.YEAR, year);
                mDate.set(Calendar.MONTH, month);
                mDate.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                mDate.set(Calendar.HOUR_OF_DAY, hourOfDay);
                mDate.set(Calendar.MINUTE, minute);
                // 实时更新标题栏文字
                updateTitle(mDate.getTimeInMillis());
            }
        });

        // 4. 初始化时间状态
        mDate.setTimeInMillis(date);
        mDate.set(Calendar.SECOND, 0); // 归零秒数
        mDateTimePicker.setCurrentDate(mDate.getTimeInMillis());

        // 5. 设置底部按钮
        setButton(context.getString(R.string.datetime_dialog_ok), this);
        setButton2(context.getString(R.string.datetime_dialog_cancel), (OnClickListener)null);

        // 6. 根据系统设置决定是否使用 24小时制
        set24HourView(DateFormat.is24HourFormat(this.getContext()));
        updateTitle(mDate.getTimeInMillis());
    }

    public void set24HourView(boolean is24HourView) {
        mIs24HourView = is24HourView;
    }

    public void setOnDateTimeSetListener(OnDateTimeSetListener callBack) {
        mOnDateTimeSetListener = callBack;
    }

    /**
     * 更新对话框标题
     * 使用 DateUtils 格式化时间戳，例如显示为 "2025年1月1日 12:00"
     */
    private void updateTitle(long date) {
        int flag =
                DateUtils.FORMAT_SHOW_YEAR |
                        DateUtils.FORMAT_SHOW_DATE |
                        DateUtils.FORMAT_SHOW_TIME;
        flag |= mIs24HourView ? DateUtils.FORMAT_24HOUR : DateUtils.FORMAT_24HOUR;
        setTitle(DateUtils.formatDateTime(this.getContext(), date, flag));
    }

    /**
     * 处理“确定”按钮点击事件
     * 将最终选中的时间戳回调给调用者。
     */
    public void onClick(DialogInterface arg0, int arg1) {
        if (mOnDateTimeSetListener != null) {
            mOnDateTimeSetListener.OnDateTimeSet(this, mDate.getTimeInMillis());
        }
    }

}