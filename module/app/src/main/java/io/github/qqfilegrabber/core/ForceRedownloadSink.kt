package io.github.qqfilegrabber.core

/**
 * 「强制重新下载」用的落盘包装（v1.1.0）：
 * 对下载队列一律回答「本地还没有」（[exists] 恒为 false），这样已下载过的文件也不会被跳过、会重新下一遍；
 * 写 .part / 发布 / 最终路径都原样交给真正的 sink。
 */
class ForceRedownloadSink(private val inner: FileSink) : FileSink {
    override fun exists(task: DownloadTask): Boolean = false

    override fun partFile(task: DownloadTask) = inner.partFile(task)

    override fun finalize(task: DownloadTask): Boolean = inner.finalize(task)

    override fun finalPath(task: DownloadTask): String = inner.finalPath(task)
}
