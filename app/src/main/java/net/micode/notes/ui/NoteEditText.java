/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 * ... (版权声明略) ...
 */

package net.micode.notes.ui;

import android.content.Context;
import android.graphics.Rect;
import android.text.Layout;
import android.text.Selection;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.URLSpan;
import android.util.AttributeSet;
import android.util.Log;
import android.view.ContextMenu;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.MenuItem.OnMenuItemClickListener;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.Toast;

import net.micode.notes.R;

import java.util.HashMap;
import java.util.Map;

/**
 * 自定义便签编辑框 (UI Component)
 * <p>
 * 职责：
 * 1. 增强原生 EditText，专门用于处理“清单模式”下的多行交互。
 * 2. 拦截软键盘按键事件：
 *    - Enter 键：分割当前行，在下方插入新项目。
 *    - Delete 键：如果光标在行首，则删除当前行并将其内容合并到上一行。
 * 3. 处理文本中的超链接 (电话、网址、邮件) 并提供上下文菜单跳转。
 * 4. 优化触摸点击时的光标定位逻辑。
 */
public class NoteEditText extends EditText {
    private static final String TAG = "NoteEditText";

    // 当前编辑框在清单列表中的索引位置
    private int mIndex;

    // 记录按键按下时的光标位置，用于判断是否在行首执行了删除操作
    private int mSelectionStartBeforeDelete;

    private static final String SCHEME_TEL = "tel:" ;
    private static final String SCHEME_HTTP = "http:" ;
    private static final String SCHEME_EMAIL = "mailto:" ;

    // 链接类型与资源 ID 的映射表
    private static final Map<String, Integer> sSchemaActionResMap = new HashMap<String, Integer>();
    static {
        sSchemaActionResMap.put(SCHEME_TEL, R.string.note_link_tel);
        sSchemaActionResMap.put(SCHEME_HTTP, R.string.note_link_web);
        sSchemaActionResMap.put(SCHEME_EMAIL, R.string.note_link_email);
    }

    /**
     * 回调接口：用于通知父容器 (NoteEditActivity) 处理列表项的增删改
     */
    public interface OnTextViewChangeListener {
        /**
         * 当用户在行首按 Delete 键时触发 (合并行)
         * @param index 当前行索引
         * @param text  当前行剩余的文本 (将被追加到上一行)
         */
        void onEditTextDelete(int index, String text);

        /**
         * 当用户按 Enter 键时触发 (分裂行/新增行)
         * @param index 新行的索引
         * @param text  移到新行的文本内容
         */
        void onEditTextEnter(int index, String text);

        /**
         * 当文本内容或焦点发生变化时触发 (用于控制复选框的显示/隐藏)
         */
        void onTextChange(int index, boolean hasText);
    }

    private OnTextViewChangeListener mOnTextViewChangeListener;

    public NoteEditText(Context context) {
        super(context, null);
        mIndex = 0;
    }

    // ================= [新增] 图片插入核心逻辑 =================

    /**
     * 插入图片到光标处
     * @param imagePath 图片的本地绝对路径
     */
    public void insertImage(String imagePath) {
        try {
            // 构造标签
            String tag = "<img src=\"" + imagePath + "\"/>";

            // 插入文本
            int start = getSelectionStart();
            getText().insert(start, "\n" + tag + "\n");

            // 注意：这里我们不再手动 setSpan，而是依赖下面的 setTextWithImages 统一处理
            // 这样逻辑更统一，不会出现“刚插进去有图，刷新后没图”的尴尬
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    public void setTextWithImages(String text) {
        // 1. 先设置纯文本
        setText(text);

        // 2. 寻找所有的 <img src="..."> 标签
        android.text.Editable editable = getText();
        String pattern = "<img src=\"(.*?)\"/>"; // 正则表达式抓取路径
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern);
        java.util.regex.Matcher m = p.matcher(text);

        while (m.find()) {
            // 获取路径
            String imagePath = m.group(1);
            int start = m.start();
            int end = m.end();

            try {
                // 3. 加载图片 (复用之前的逻辑)
                int width = getWidth() - getPaddingLeft() - getPaddingRight();
                if (width <= 0) width = 1000;
                int height = 1000;

                android.graphics.Bitmap bitmap = net.micode.notes.tool.MediaUtils.getCompressedBitmap(imagePath, width, height);
                if (bitmap != null) {
                    android.graphics.drawable.Drawable drawable = new android.graphics.drawable.BitmapDrawable(getResources(), bitmap);
                    int imgWidth = drawable.getIntrinsicWidth();
                    int imgHeight = drawable.getIntrinsicHeight();

                    if (imgWidth > width) {
                        float ratio = (float) width / imgWidth;
                        imgWidth = width;
                        imgHeight = (int) (imgHeight * ratio);
                    }
                    drawable.setBounds(0, 0, imgWidth, imgHeight);

                    // 4. 使用我们修复版 CenterImageSpan
                    CenterImageSpan span = new CenterImageSpan(drawable, imagePath);
                    editable.setSpan(span, start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
    public void setIndex(int index) {
        mIndex = index;
    }

    public void setOnTextViewChangeListener(OnTextViewChangeListener listener) {
        mOnTextViewChangeListener = listener;
    }

    public NoteEditText(Context context, AttributeSet attrs) {
        super(context, attrs, android.R.attr.editTextStyle);
    }

    public NoteEditText(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    /**
     * 处理触摸事件
     * <p>
     * 逻辑说明：
     * 这里手动计算了点击坐标对应的字符偏移量，并强制设置光标位置。
     * 这样做是为了解决在某些复杂布局或包含富文本时，原生 EditText 光标定位不准的问题。
     */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                int x = (int) event.getX();
                int y = (int) event.getY();
                x -= getTotalPaddingLeft();
                y -= getTotalPaddingTop();
                x += getScrollX();
                y += getScrollY();

                Layout layout = getLayout();
                int line = layout.getLineForVertical(y);
                int off = layout.getOffsetForHorizontal(line, x);
                Selection.setSelection(getText(), off);
                break;
        }

        return super.onTouchEvent(event);
    }

    /**
     * 键盘按下事件拦截
     * 记录关键状态，实际逻辑在 onKeyUp 中执行。
     */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ENTER:
                // 拦截 Enter 键，防止原生换行（因为我们要创建新 Item）
                if (mOnTextViewChangeListener != null) {
                    return false;
                }
                break;
            case KeyEvent.KEYCODE_DEL:
                // 记录按下删除键瞬间的光标位置，用于 onKeyUp 判断是否在行首
                mSelectionStartBeforeDelete = getSelectionStart();
                break;
            default:
                break;
        }
        return super.onKeyDown(keyCode, event);
    }

    /**
     * 键盘抬起事件处理 (核心交互逻辑)
     */
    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch(keyCode) {
            case KeyEvent.KEYCODE_DEL:
                // 逻辑：如果删除前光标在 0 位置，且不是第一行，说明用户想合并到上一行
                if (mOnTextViewChangeListener != null) {
                    if (0 == mSelectionStartBeforeDelete && mIndex != 0) {
                        mOnTextViewChangeListener.onEditTextDelete(mIndex, getText().toString());
                        return true;
                    }
                } else {
                    Log.d(TAG, "OnTextViewChangeListener was not seted");
                }
                break;
            case KeyEvent.KEYCODE_ENTER:
                // 逻辑：将当前光标后的文字剪切下来，传给 Listener 创建新行
                if (mOnTextViewChangeListener != null) {
                    int selectionStart = getSelectionStart();
                    String text = getText().subSequence(selectionStart, length()).toString();
                    setText(getText().subSequence(0, selectionStart)); // 保留光标前的内容
                    mOnTextViewChangeListener.onEditTextEnter(mIndex + 1, text);
                } else {
                    Log.d(TAG, "OnTextViewChangeListener was not seted");
                }
                break;
            default:
                break;
        }
        return super.onKeyUp(keyCode, event);
    }

    /**
     * 焦点变化处理
     * 当失去焦点且内容为空时，通知父容器可能需要隐藏该项前面的复选框或占位符。
     */
    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
        if (mOnTextViewChangeListener != null) {
            if (!focused && TextUtils.isEmpty(getText())) {
                mOnTextViewChangeListener.onTextChange(mIndex, false);
            } else {
                mOnTextViewChangeListener.onTextChange(mIndex, true);
            }
        }
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
    }

    /**
     * 创建上下文菜单 (长按菜单)
     * <p>
     * 逻辑：
     * 检查选中的文本是否包含 URLSpan (电话、网址等)。
     * 如果包含，添加对应的菜单项（如“拨打电话”、“打开网页”），并处理点击跳转。
     */
    @Override
    protected void onCreateContextMenu(ContextMenu menu) {
        if (getText() instanceof Spanned) {
            int selStart = getSelectionStart();
            int selEnd = getSelectionEnd();

            int min = Math.min(selStart, selEnd);
            int max = Math.max(selStart, selEnd);

            final URLSpan[] urls = ((Spanned) getText()).getSpans(min, max, URLSpan.class);
            if (urls.length == 1) {
                int defaultResId = 0;
                for(String schema: sSchemaActionResMap.keySet()) {
                    if(urls[0].getURL().indexOf(schema) >= 0) {
                        defaultResId = sSchemaActionResMap.get(schema);
                        break;
                    }
                }

                if (defaultResId == 0) {
                    defaultResId = R.string.note_link_other;
                }

                menu.add(0, 0, 0, defaultResId).setOnMenuItemClickListener(
                        new OnMenuItemClickListener() {
                            public boolean onMenuItemClick(MenuItem item) {
                                // 执行跳转 Intent
                                urls[0].onClick(NoteEditText.this);
                                return true;
                            }
                        });
            }
        }
        super.onCreateContextMenu(menu);
    }
}