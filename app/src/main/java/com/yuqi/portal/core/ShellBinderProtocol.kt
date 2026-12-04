package com.yuqi.portal.core

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Parcelable

/**
 * Shizuku UserService 的 Binder 协议（手写 transaction，避免 AIDL 在含中文的工程路径下编译失败）。
 *
 * 请求：writeInterfaceToken → writeString(command) → writeInt(timeoutMs)
 * 应答：writeNoException → writeString("__YQ_EXIT__<code>\n<output>")
 */
internal object ShellBinderProtocol {

    const val DESCRIPTOR = "com.yuqi.portal.core.IYqShell"
    const val TRANSACT_EXEC = IBinder.FIRST_CALL_TRANSACTION
    const val TRANSACT_DESTROY = IBinder.FIRST_CALL_TRANSACTION + 1

    fun exec(binder: IBinder, command: String, timeoutMs: Int): String? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeString(command)
            data.writeInt(timeoutMs)
            if (!binder.transact(TRANSACT_EXEC, data, reply, 0)) return null
            reply.readException()
            reply.readString()
        } catch (_: Exception) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}

/** 服务端 Binder：只处理 exec / destroy 两个 transaction。 */
internal class ShellServiceBinder(
    private val executor: (String, Int) -> String
) : Binder() {

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        when (code) {
            ShellBinderProtocol.TRANSACT_EXEC -> {
                data.enforceInterface(ShellBinderProtocol.DESCRIPTOR)
                val command = data.readString().orEmpty()
                val timeout = data.readInt()
                val result = executor(command, timeout)
                reply?.writeNoException()
                reply?.writeString(result)
                return true
            }

            ShellBinderProtocol.TRANSACT_DESTROY -> {
                reply?.writeNoException()
                return true
            }

            INTERFACE_TRANSACTION -> {
                reply?.writeString(ShellBinderProtocol.DESCRIPTOR)
                return true
            }
        }
        return super.onTransact(code, data, reply, flags)
    }
}
