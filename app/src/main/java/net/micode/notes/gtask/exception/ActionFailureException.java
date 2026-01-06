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

package net.micode.notes.gtask.exception;

/**
 * @Author: 林迪文
 * @Updator: 林迪文
 * @Date: 2025/12/20 16:10
 * @Description: 定义一个自定义的运行时异常，用来表示某个操作执行失败的情况。
 * 尤其是在处理Google Task相关的逻辑时，如果某个操作没有成功，就可以抛出这个异常。
 */
public class ActionFailureException extends RuntimeException {
    // 这个序列化ID主要是为了在序列化和反序列化时，能够保持类版本的兼容性。
    // 虽然是运行时异常，但加了也更规范，预防以后万一需要序列化这个异常对象。
    private static final long serialVersionUID = 4425249765923293627L;

    public ActionFailureException() {
        super(); // 调用父类RuntimeException的无参构造方法
    }

    public ActionFailureException(String paramString) {
        super(paramString); // 调用父类RuntimeException的带消息参数的构造方法
    }

    public ActionFailureException(String paramString, Throwable paramThrowable) {
        super(paramString, paramThrowable); // 与上面类似
    }
}