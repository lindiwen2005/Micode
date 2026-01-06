/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may not use this file except in compliance with the License.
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

package net.micode.notes.gtask.exception;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date: 2025/12/19 20:10
 * @Description: 定义一个用于表示网络失败的异常。
 */
public class NetworkFailureException extends Exception {
    // 序列化版本ID
    private static final long serialVersionUID = 2107610287180234136L;

    // 下面是几个重载的构造方法，它们最终都是调用父类 Exception 的构造方法来完成初始化
    public NetworkFailureException() {
        super();
    }

    // 只允许传入一个描述性的错误信息字符串
    public NetworkFailureException(String paramString) {
        super(paramString); // 把错误信息传给父类
    }

    // 不仅能提供错误信息，还能把原始异常也包装进来。
    public NetworkFailureException(String paramString, Throwable paramThrowable) {
        super(paramString, paramThrowable);
    }
}