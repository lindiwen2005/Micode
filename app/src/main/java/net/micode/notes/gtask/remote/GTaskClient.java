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

import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AccountManagerFuture;
import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.gtask.data.Node;
import net.micode.notes.gtask.data.Task;
import net.micode.notes.gtask.data.TaskList;
import net.micode.notes.gtask.exception.ActionFailureException;
import net.micode.notes.gtask.exception.NetworkFailureException;
import net.micode.notes.tool.GTaskStringUtils;
import net.micode.notes.ui.NotesPreferenceActivity;

import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.ClientProtocolException;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.cookie.Cookie;
import org.apache.http.impl.client.BasicCookieStore;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.params.BasicHttpParams;
import org.apache.http.params.HttpConnectionParams;
import org.apache.http.params.HttpParams;
import org.apache.http.params.HttpProtocolParams;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.LinkedList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;


/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date 2025/12/21 19:20
 * @Description 这个类是专门跟Google Tasks服务器打交道的。登录、获取、修改便签数据，都靠它了。可以理解成一个封装好的网络请求工具。
 */
public class GTaskClient {
    // 日志的标签，方便在Logcat里按这个名字过滤，只看这个类相关的日志
    private static final String TAG = GTaskClient.class.getSimpleName();

    // Google Tasks的基础网址
    private static final String GTASK_URL = "https://mail.google.com/tasks/";

    // 获取数据的GET请求地址
    private static final String GTASK_GET_URL = "https://mail.google.com/tasks/ig";

    // 提交数据的POST请求地址
    private static final String GTASK_POST_URL = "https://mail.google.com/tasks/r/ig";

    // 单例模式，保证整个App里只有一个GTaskClient实例
    private static GTaskClient mInstance = null;

    // 用来发HTTP请求的客户端，是Apache提供的库
    private DefaultHttpClient mHttpClient;

    // 实际使用的GET地址，可能会根据邮箱域名变化
    private String mGetUrl;

    // 实际使用的POST地址
    private String mPostUrl;

    // 客户端版本号。发请求时得带上，服务器要根据这个判断
    private long mClientVersion;

    // 登录状态的标记
    private boolean mLoggedin;

    // 上次登录成功的时间戳，用来判断登录状态是否过期
    private long mLastLoginTime;

    // 操作ID，每次操作递增，防止请求重复
    private int mActionId;

    // 当前登录的Google账户信息
    private Account mAccount;

    // 用来批量提交更新操作的JSON数组
    private JSONArray mUpdateArray;

    // 私有的构造方法，不让外面直接new，配合getInstance()实现单例
    private GTaskClient() {
        mHttpClient = null;
        mGetUrl = GTASK_GET_URL; // 默认用官方地址
        mPostUrl = GTASK_POST_URL;
        mClientVersion = -1; // 默认-1，表示还没从服务器获取
        mLoggedin = false; // 默认未登录
        mLastLoginTime = 0;
        mActionId = 1; // 从1开始
        mAccount = null;
        mUpdateArray = null;
    }

    /**
     * 获取GTaskClient的唯一实例
     */
    public static synchronized GTaskClient getInstance() {
        // synchronized关键字是用来防止多线程下重复创建实例的
        if (mInstance == null) {
            mInstance = new GTaskClient();
        }
        return mInstance;
    }

    /**
     * 核心的登录逻辑
     * @param activity 需要一个Activity作为上下文，给AccountManager用
     * @return 登录成功还是失败
     */
    public boolean login(Activity activity) {
        // 假设登录状态5分钟过期，超时了就需要重新登录，避免token失效
        final long interval = 1000 * 60 * 5; // 5分钟的毫秒数
        if (mLastLoginTime + interval < System.currentTimeMillis()) {
            mLoggedin = false; // 标记为未登录
        }

        // 如果用户在设置里切换了同步的Google账户，那之前的登录状态就作废了，也得重新登录
        if (mLoggedin
                && !TextUtils.equals(getSyncAccount().name, NotesPreferenceActivity
                .getSyncAccountName(activity))) {
            mLoggedin = false;
        }

        // 如果已经是登录状态，就没必要再走一遍登录流程了，直接返回成功
        if (mLoggedin) {
            Log.d(TAG, "already logged in");
            return true;
        }

        mLastLoginTime = System.currentTimeMillis(); // 更新一下最后登录时间
        // 调用下面的方法去获取Google账户的认证令牌(token)，这是第一步
        String authToken = loginGoogleAccount(activity, false);
        if (authToken == null) {
            Log.e(TAG, "login google account failed"); // 拿不到token，直接失败
            return false;
        }

        // 如果登录的邮箱不是标准的gmail.com或者googlemail.com，需要拼接一个特殊的URL
        if (!(mAccount.name.toLowerCase().endsWith("gmail.com") || mAccount.name.toLowerCase()
                .endsWith("googlemail.com"))) {
            StringBuilder url = new StringBuilder(GTASK_URL).append("a/");
            int index = mAccount.name.indexOf('@') + 1;
            String suffix = mAccount.name.substring(index); // 截取@后面的域名
            url.append(suffix + "/");
            mGetUrl = url.toString() + "ig"; // 拼出新的请求地址
            mPostUrl = url.toString() + "r/ig";

            // 用这个定制的URL去尝试登录
            if (tryToLoginGtask(activity, authToken)) {
                mLoggedin = true;
            }
        }

        // 如果上面用定制URL没登录成功，或者压根就不是定制邮箱，就用官方标准URL再试一次
        if (!mLoggedin) {
            mGetUrl = GTASK_GET_URL;
            mPostUrl = GTASK_POST_URL;
            if (!tryToLoginGtask(activity, authToken)) {
                return false; // 标准地址也失败了，那就是真的失败了
            }
        }

        mLoggedin = true; // 登录成功，打上标记
        return true;
    }

    /**
     * 和Android系统的账户系统交互，获取指定Google账户的AuthToken
     * @param activity 上下文
     * @param invalidateToken 是否需要让旧的token失效
     * @return 获取到的AuthToken字符串，失败则为null
     */
    private String loginGoogleAccount(Activity activity, boolean invalidateToken) {
        String authToken;
        // 这是Android系统里专门管理各种账户的工具
        AccountManager accountManager = AccountManager.get(activity);
        // 按"com.google"这个类型，拿到手机上所有登录过的Google账户
        Account[] accounts = accountManager.getAccountsByType("com.google");

        if (accounts.length == 0) {
            Log.e(TAG, "there is no available google account"); // 手机上一个Google账户都没有
            return null;
        }

        // 从SharedPreferences里读取用户在设置页面选好的账户名
        String accountName = NotesPreferenceActivity.getSyncAccountName(activity);
        Account account = null;
        // 遍历手机里的所有Google账户
        for (Account a : accounts) {
            // 找到跟我们设置里存的账户名一样的那个
            if (a.name.equals(accountName)) {
                account = a;
                break;
            }
        }
        if (account != null) {
            mAccount = account; // 找到了就存到成员变量里
        } else {
            // 如果系统账户里找不到设置里存的那个名字，说明可能账户被移除了
            Log.e(TAG, "unable to get an account with the same name in the settings");
            return null;
        }

        // 开始获取token，这是一个异步操作
        AccountManagerFuture<Bundle> accountManagerFuture = accountManager.getAuthToken(account,
                "goanna_mobile", null, activity, null, null); // "goanna_mobile"是Google Tasks服务的类型名
        try {
            // getResult()会阻塞当前线程，直到异步操作有结果返回
            Bundle authTokenBundle = accountManagerFuture.getResult();
            authToken = authTokenBundle.getString(AccountManager.KEY_AUTHTOKEN);
            if (invalidateToken) {
                // 如果需要，就让刚才拿到的这个token失效，然后递归调用自己，重新走一遍流程获取一个新的。
                // 这一般是在token过期认证失败后才需要做的。
                accountManager.invalidateAuthToken("com.google", authToken);
                loginGoogleAccount(activity, false);
            }
        } catch (Exception e) {
            // 获取token的过程中可能出现各种异常
            Log.e(TAG, "get auth token failed");
            authToken = null;
        }

        return authToken;
    }

    /**
     * 用上一步拿到的token尝试登录Gtask。这里面有个重试机制，如果第一次失败了，会认为token过期了，然后让它失效再重新获取一次，再试。
     * @param activity 上下文
     * @param authToken 认证令牌
     * @return 登录成功返回true
     */
    private boolean tryToLoginGtask(Activity activity, String authToken) {
        // 先直接用传进来的token试一次
        if (!loginGtask(authToken)) {
            // 如果失败了，很可能是token过期了。
            // 重新调用loginGoogleAccount，并且第二个参数传true，意思是让旧的token失效
            authToken = loginGoogleAccount(activity, true);
            if (authToken == null) {
                Log.e(TAG, "login google account failed"); // 重新获取token都失败了，那肯定不行
                return false;
            }

            // 用新拿到的token再试最后一次
            if (!loginGtask(authToken)) {
                Log.e(TAG, "login gtask failed"); // 换了新token还不行，那就是网络或者其他问题了
                return false;
            }
        }
        return true;
    }

    /**
     * 这是真正执行网络操作的地方。它会配置好HttpClient，发一个GET请求到Google服务器，拿到登录后的Cookie和后面操作要用的clientVersion。
     * @param authToken 认证令牌
     * @return 登录成功返回true
     */
    private boolean loginGtask(String authToken) {
        int timeoutConnection = 10000; // 连接超时时间，10秒
        int timeoutSocket = 15000; // socket通信超时时间，15秒
        HttpParams httpParameters = new BasicHttpParams();
        // 把超时设置放进参数里
        HttpConnectionParams.setConnectionTimeout(httpParameters, timeoutConnection);
        HttpConnectionParams.setSoTimeout(httpParameters, timeoutSocket);
        // DefaultHttpClient是发HTTP请求的主力军，把超时参数给它
        mHttpClient = new DefaultHttpClient(httpParameters);
        // 建一个存Cookie的地方。登录成功后服务器会给我们发Cookie，后面带着它访问就不用再登录了
        BasicCookieStore localBasicCookieStore = new BasicCookieStore();
        mHttpClient.setCookieStore(localBasicCookieStore);
        // 这个ExpectContinue握手协议关掉，能提高点效率
        HttpProtocolParams.setUseExpectContinue(mHttpClient.getParams(), false);

        // 开始正式登录
        try {
            // 把token拼接到URL后面作为认证参数
            String loginUrl = mGetUrl + "?auth=" + authToken;
            HttpGet httpGet = new HttpGet(loginUrl);
            HttpResponse response = null;
            response = mHttpClient.execute(httpGet); // 发送请求

            // 从HttpClient里把服务器返回的Cookie拿出来
            List<Cookie> cookies = mHttpClient.getCookieStore().getCookies();
            boolean hasAuthCookie = false;
            // 遍历所有Cookie，看看有没有名字里带"GTL"的
            for (Cookie cookie : cookies) {
                if (cookie.getName().contains("GTL")) {
                    hasAuthCookie = true; // "GTL"是Google Tasks登录凭证的Cookie名
                }
            }
            if (!hasAuthCookie) {
                Log.w(TAG, "it seems that there is no auth cookie"); // 没拿到关键的Cookie，后面可能会有问题
            }

            // 把响应内容读出来转成字符串，具体实现在下面的getResponseContent方法
            String resString = getResponseContent(response.getEntity());
            // 返回的不是纯JSON，是一段网页代码，我们需要的数据在_setup()这个js函数里，得手动截取出来
            String jsBegin = "_setup(";
            String jsEnd = ")}</script>";
            int begin = resString.indexOf(jsBegin);
            int end = resString.lastIndexOf(jsEnd);
            String jsString = null;
            if (begin != -1 && end != -1 && begin < end) {
                jsString = resString.substring(begin + jsBegin.length(), end); // 截取中间的JSON部分
            }
            JSONObject js = new JSONObject(jsString); // 把截出来的字符串转成JSON对象
            mClientVersion = js.getLong("v"); // 从JSON里把"v"这个key对应的值拿出来，这就是客户端版本号，后面发请求都要带上
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            return false;
        } catch (Exception e) {
            // 网络异常
            Log.e(TAG, "httpget gtask_url failed");
            return false;
        }

        return true;
    }

    /**
     * 获取一个自增的操作ID
     */
    private int getActionId() {
        return mActionId++; // 每次调用都加1，保证每个操作的ID不一样
    }

    /**
     * 创建一个已经配置好请求头的HttpPost对象，方便复用
     */
    private HttpPost createHttpPost() {
        HttpPost httpPost = new HttpPost(mPostUrl);
        // 设置请求头，告诉服务器我们发的是表单数据，编码是UTF-8
        httpPost.setHeader("Content-Type", "application/x-www-form-urlencoded;charset=utf-8");
        // AT: 1 这个头应该是Google Tasks API的特定要求
        httpPost.setHeader("AT", "1");
        return httpPost;
    }

    /**
     * @Description 从HTTP响应实体(HttpEntity)里把返回的内容读成一个字符串。这个方法比较关键，因为它还处理了服务器可能返回的gzip压缩数据。
     * @param entity http响应实体
     * @return 响应内容的字符串
     * @throws IOException
     */
    private String getResponseContent(HttpEntity entity) throws IOException {
        String contentEncoding = null;
        if (entity.getContentEncoding() != null) {
            contentEncoding = entity.getContentEncoding().getValue(); // 先看看服务器返回的数据有没有被压缩
            Log.d(TAG, "encoding: " + contentEncoding);
        }

        InputStream input = entity.getContent(); // 拿到原始的输入流（字节流）
        // 如果内容是gzip或者deflate压缩的，就要用对应的流来解压，不然读出来是乱码
        if (contentEncoding != null && contentEncoding.equalsIgnoreCase("gzip")) {
            input = new GZIPInputStream(entity.getContent()); // GZIPInputStream是专门解压gzip格式的
        } else if (contentEncoding != null && contentEncoding.equalsIgnoreCase("deflate")) {
            Inflater inflater = new Inflater(true);
            input = new InflaterInputStream(entity.getContent(), inflater);
        }

        try {
            InputStreamReader isr = new InputStreamReader(input); // 字节流转字符流，做编码翻译
            BufferedReader br = new BufferedReader(isr); // 加个缓冲，读起来快一点
            StringBuilder sb = new StringBuilder(); // 用StringBuilder来拼接字符串，效率高

            while (true) {
                String buff = br.readLine(); // 一行一行地读
                if (buff == null) {
                    return sb.toString(); // 读完了，把结果转成String返回
                }
                sb = sb.append(buff); // 把读到的内容拼到sb里
            }
        } finally {
            // finally代码块里的内容，不管try里面有没有出异常，都一定会执行
            input.close(); // 确保输入流一定会被关闭，这是为了防止资源泄漏，好习惯
        }
    }

    /**
     * 封装一个通用的POST请求方法。所有需要向服务器提交数据的操作（比如新建、修改）都走这里。
     * @param js 包含所有操作指令的JSON对象
     * @return 服务器返回的JSON对象
     * @throws NetworkFailureException
     */
    private JSONObject postRequest(JSONObject js) throws NetworkFailureException {
        // 发请求前先看看登录了没，没登录就直接报错
        if (!mLoggedin) {
            Log.e(TAG, "please login first");
            throw new ActionFailureException("not logged in");
        }

        HttpPost httpPost = createHttpPost(); // 复用前面写好的方法，把请求头都设好
        try {
            // 建个list，用来放要POST的参数
            LinkedList<BasicNameValuePair> list = new LinkedList<BasicNameValuePair>();
            // Google的接口要求把整个JSON操作数据包转成字符串，然后放到一个名叫"r"的参数里
            list.add(new BasicNameValuePair("r", js.toString()));
            // 把参数列表打包成http请求能认识的实体格式，编码用UTF-8
            UrlEncodedFormEntity entity = new UrlEncodedFormEntity(list, "UTF-8");
            httpPost.setEntity(entity);

            // 发送
            HttpResponse response = mHttpClient.execute(httpPost);
            // 用上面写好的方法把返回结果读出来
            String jsString = getResponseContent(response.getEntity());
            return new JSONObject(jsString); // 把返回的字符串转成JSON对象，方便后面解析

        } catch (ClientProtocolException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new NetworkFailureException("postRequest failed"); // 协议错误，一般是客户端代码问题
        } catch (IOException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new NetworkFailureException("postRequest failed"); // IO异常，多半是网络不通
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("unable to convert response content to jsonobject"); // 返回的数据不是标准的JSON，解析不了
        } catch (Exception e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("error occurs when posting request"); // 兜底
        }
    }

    // 新建一个任务
    public void createTask(Task task) throws NetworkFailureException {
        commitUpdate(); // 发新请求之前，先把之前攒着的更新操作（比如改名字）都提交了，保证数据一致
        try {
            JSONObject jsPost = new JSONObject(); // 创建一个JSON对象，作为整个请求的数据包
            JSONArray actionList = new JSONArray(); // 再创建一个JSON数组，专门放具体的操作指令

            // 调用Task对象自己的方法，生成一个符合Gtask API规范的'创建'操作，然后塞到actionList里
            actionList.put(task.getCreateAction(getActionId()));
            // 把actionList和客户端版本号都塞到请求数据包里
            jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, actionList);
            jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

            // 调用咱们封装好的post方法发出去
            JSONObject jsResponse = postRequest(jsPost);
            // 解析服务器返回的结果
            JSONObject jsResult = (JSONObject) jsResponse.getJSONArray(
                    GTaskStringUtils.GTASK_JSON_RESULTS).get(0);
            // 从返回结果里把Google服务器给这个新任务分配的唯一ID（gid）拿出来，存回我们自己的Task对象里。修改删除都靠这个ID
            task.setGid(jsResult.getString(GTaskStringUtils.GTASK_JSON_NEW_ID));

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("create task: handing jsonobject failed");
        }
    }

    // 新建一个任务清单（就是便签夹）
    public void createTaskList(TaskList tasklist) throws NetworkFailureException {
        commitUpdate(); // 同样，先提交本地缓存的修改
        try {
            // 下面的逻辑和createTask几乎一模一样，就是把Task对象换成了TaskList对象
            JSONObject jsPost = new JSONObject();
            JSONArray actionList = new JSONArray();

            actionList.put(tasklist.getCreateAction(getActionId()));
            jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, actionList);

            jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

            JSONObject jsResponse = postRequest(jsPost);
            JSONObject jsResult = (JSONObject) jsResponse.getJSONArray(
                    GTaskStringUtils.GTASK_JSON_RESULTS).get(0);
            // 把服务器返回的新gid存到TaskList对象里
            tasklist.setGid(jsResult.getString(GTaskStringUtils.GTASK_JSON_NEW_ID));

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("create tasklist: handing jsonobject failed");
        }
    }

    // 提交攒着的一批更新
    public void commitUpdate() throws NetworkFailureException {
        if (mUpdateArray != null) { // 先检查下有没有攒着没提交的更新
            try {
                // 这个方法就是把mUpdateArray里攒的一堆更新操作一次性发给服务器，比一条一条发效率高
                JSONObject jsPost = new JSONObject();

                jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, mUpdateArray);

                jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

                postRequest(jsPost);
                mUpdateArray = null; // 发完之后，把这个数组清空，免得下次重复提交
            } catch (JSONException e) {
                Log.e(TAG, e.toString());
                e.printStackTrace();
                throw new ActionFailureException("commit update: handing jsonobject failed");
            }
        }
    }

    // 把一个“更新”操作（比如修改标题、备注）加到待提交的数组里
    public void addUpdateNode(Node node) throws NetworkFailureException {
        if (node != null) { // 先判空
            // 这里做了个优化。如果攒的操作超过10个了，就先自动提交一次。估计是怕一次性提交太多数据，服务器那边会报错或者超时
            if (mUpdateArray != null && mUpdateArray.length() > 10) {
                commitUpdate();
            }

            if (mUpdateArray == null) // 如果数组还是空的，就new一个出来
                mUpdateArray = new JSONArray();
            // 把当前的更新操作加到待提交的数组里
            mUpdateArray.put(node.getUpdateAction(getActionId()));
        }
    }

    // 移动一个任务
    public void moveTask(Task task, TaskList preParent, TaskList curParent)
            throws NetworkFailureException {
        commitUpdate(); // 先提交缓存的更新
        try {
            JSONObject jsPost = new JSONObject();
            JSONArray actionList = new JSONArray();
            JSONObject action = new JSONObject();

            // 告诉服务器，这次操作的类型是'move'
            action.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_MOVE);
            action.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, getActionId());
            action.put(GTaskStringUtils.GTASK_JSON_ID, task.getGid()); // 要移动的那个任务的ID
            // 判断一下是不是在同一个列表里移动
            if (preParent == curParent && task.getPriorSibling() != null) {
                // 如果是，并且不是移动到第一个位置，就需要告诉服务器它前面的那个兄弟节点是谁，这样服务器才知道要把它插到哪儿
                action.put(GTaskStringUtils.GTASK_JSON_PRIOR_SIBLING_ID, task.getPriorSibling());
            }
            action.put(GTaskStringUtils.GTASK_JSON_SOURCE_LIST, preParent.getGid()); // 原来的父列表ID
            action.put(GTaskStringUtils.GTASK_JSON_DEST_PARENT, curParent.getGid()); // 目标父列表ID
            if (preParent != curParent) {
                // 如果是跨列表移动，还得告诉服务器目标列表的ID
                action.put(GTaskStringUtils.GTASK_JSON_DEST_LIST, curParent.getGid());
            }
            actionList.put(action);
            jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, actionList);

            jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

            postRequest(jsPost);

        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("move task: handing jsonobject failed");
        }
    }

    // 删除一个节点（可以是任务，也可以是任务清单）
    public void deleteNode(Node node) throws NetworkFailureException {
        commitUpdate();
        try {
            JSONObject jsPost = new JSONObject();
            JSONArray actionList = new JSONArray();

            // 这里不是直接发一个'delete'指令，而是把节点的deleted状态改成true
            node.setDeleted(true);
            // 然后发一个'update'指令。这应该是Gtask API的设计，逻辑删除而不是物理删除
            actionList.put(node.getUpdateAction(getActionId()));
            jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, actionList);

            jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

            postRequest(jsPost);
            mUpdateArray = null; // 这个命名不太规范，deleteNode里面还把mUpdateArray清空了，应该在commitUpdate里做才对
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("delete node: handing jsonobject failed");
        }
    }

    // 获取所有的任务清单
    public JSONArray getTaskLists() throws NetworkFailureException {
        if (!mLoggedin) { // 还是先检查登录状态
            Log.e(TAG, "please login first");
            throw new ActionFailureException("not logged in");
        }

        try {
            HttpGet httpGet = new HttpGet(mGetUrl); // 获取列表是用GET请求
            HttpResponse response = null;
            response = mHttpClient.execute(httpGet);

            // 和登录时一样，返回的是网页代码，需要从_setup()里把数据截取出来
            String resString = getResponseContent(response.getEntity());
            String jsBegin = "_setup(";
            String jsEnd = ")}</script>";
            int begin = resString.indexOf(jsBegin);
            int end = resString.lastIndexOf(jsEnd);
            String jsString = null;
            if (begin != -1 && end != -1 && begin < end) {
                jsString = resString.substring(begin + jsBegin.length(), end);
            }
            JSONObject js = new JSONObject(jsString);
            // 数据在't'对象的'lists'数组里
            return js.getJSONObject("t").getJSONArray(GTaskStringUtils.GTASK_JSON_LISTS);
        } catch (ClientProtocolException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new NetworkFailureException("gettasklists: httpget failed");
        } catch (IOException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new NetworkFailureException("gettasklists: httpget failed");
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("get task lists: handing jasonobject failed");
        }
    }

    // 获取某个清单下的所有任务
    public JSONArray getTaskList(String listGid) throws NetworkFailureException {
        commitUpdate(); // 获取某个列表的详细内容前，也先把本地的修改提交了，保证拿到的是最新的状态
        try {
            JSONObject jsPost = new JSONObject();
            JSONArray actionList = new JSONArray();
            JSONObject action = new JSONObject();

            action.put(GTaskStringUtils.GTASK_JSON_ACTION_TYPE,
                    GTaskStringUtils.GTASK_JSON_ACTION_TYPE_GETALL); // 操作类型是'get_all'
            action.put(GTaskStringUtils.GTASK_JSON_ACTION_ID, getActionId());
            action.put(GTaskStringUtils.GTASK_JSON_LIST_ID, listGid); // 告诉服务器要哪个列表的数据
            action.put(GTaskStringUtils.GTASK_JSON_GET_DELETED, false); // 不获取已经删除的任务
            actionList.put(action);
            jsPost.put(GTaskStringUtils.GTASK_JSON_ACTION_LIST, actionList);

            jsPost.put(GTaskStringUtils.GTASK_JSON_CLIENT_VERSION, mClientVersion);

            JSONObject jsResponse = postRequest(jsPost);
            // 从返回结果里拿到'tasks'这个数组，里面就是这个列表下所有的任务了
            return jsResponse.getJSONArray(GTaskStringUtils.GTASK_JSON_TASKS);
        } catch (JSONException e) {
            Log.e(TAG, e.toString());
            e.printStackTrace();
            throw new ActionFailureException("get task list: handing jsonobject failed");
        }
    }

    // 一个简单的getter，给外面获取当前是哪个账户在同步
    public Account getSyncAccount() {
        return mAccount;
    }

    // 把待提交的更新数组清空，一般是同步出错了或者取消同步的时候调用
    public void resetUpdateArray() {
        mUpdateArray = null;
    }
}
