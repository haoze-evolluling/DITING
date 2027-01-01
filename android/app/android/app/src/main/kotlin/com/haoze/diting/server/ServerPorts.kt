package com.haoze.diting.server

object ServerPorts {
    const val INTERNAL_PORT = 1053
    const val LOCAL_PORT = 1054
    const val DEFAULT_ROOT_PORT = 53
    const val MIN_PORT = 1
    const val MAX_PORT = 65535
    const val MIN_UNPRIVILEGED_PORT = 1024

    fun isValid(port: Int): Boolean = port in MIN_PORT..MAX_PORT

    fun normalize(port: Int, preferRoot: Boolean): Int {
        if (!isValid(port)) {
            return if (preferRoot) DEFAULT_ROOT_PORT else INTERNAL_PORT
        }
        if (!preferRoot && port < MIN_UNPRIVILEGED_PORT) return INTERNAL_PORT
        return port
    }

    fun localPortFor(lanPort: Int): Int =
        if (lanPort == LOCAL_PORT) LOCAL_PORT + 1 else LOCAL_PORT

    /**
     * 内核实际监听的端口：配置端口本身可以绑定（≥ 1024）时直接监听它，只有特权端口
     * （如 Root 模式默认的 53）才回落到 [INTERNAL_PORT]，由 Root 重定向脚本转发进来。
     */
    fun enginePortFor(port: Int): Int =
        if (isValid(port) && port >= MIN_UNPRIVILEGED_PORT) port else INTERNAL_PORT
}
